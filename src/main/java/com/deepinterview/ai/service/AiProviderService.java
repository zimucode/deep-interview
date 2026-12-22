package com.deepinterview.ai.service;

import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.AiPurpose;
import com.deepinterview.ai.AiRequest;
import com.deepinterview.ai.AiResponse;
import com.deepinterview.ai.ModelCallRecorder;
import com.deepinterview.ai.domain.AiProviderCatalog;
import com.deepinterview.ai.domain.AiProviderStatus;
import com.deepinterview.ai.mapper.AiProviderMapper;
import com.deepinterview.ai.mapper.AiProviderRecord;
import com.deepinterview.ai.web.AiProviderDtos;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 个人模型接入的业务：列表、保存、删除、测试连接、设为默认。
 *
 * <p>所有操作都限定在 userId 范围内；Key 只以密文入库，响应 DTO 只告诉前端 hasKey。
 */
@Service
public class AiProviderService {

    private static final Logger log = LoggerFactory.getLogger(AiProviderService.class);

    /** 探活调用的 Prompt 版本，写入 model_call 便于回溯。 */
    public static final String TEST_PROMPT_VERSION = "ai.config.test.v1";

    private static final int MAX_API_KEY_LENGTH = 4096;

    private final AiProviderMapper aiProviderMapper;

    private final ApiKeyCipher apiKeyCipher;

    private final UserAiClientFactory userAiClientFactory;

    private final AiClientRouter aiClientRouter;

    private final ModelCallRecorder modelCallRecorder;

    public AiProviderService(AiProviderMapper aiProviderMapper, ApiKeyCipher apiKeyCipher,
                             UserAiClientFactory userAiClientFactory, AiClientRouter aiClientRouter,
                             ModelCallRecorder modelCallRecorder) {
        this.aiProviderMapper = aiProviderMapper;
        this.apiKeyCipher = apiKeyCipher;
        this.userAiClientFactory = userAiClientFactory;
        this.aiClientRouter = aiClientRouter;
        this.modelCallRecorder = modelCallRecorder;
    }

    /**
     * 本人已配置的模型供应商列表。
     */
    public List<AiProviderDtos.ProviderView> list(Long userId) {
        List<AiProviderDtos.ProviderView> result = new ArrayList<>();
        for (AiProviderRecord record : aiProviderMapper.findByUserId(userId)) {
            result.add(AiProviderDtos.ProviderView.from(record));
        }
        return result;
    }

    /**
     * 新增或编辑配置。编辑时 apiKey 为空表示沿用旧密文；保存后状态重置为待验证。
     */
    @Transactional
    public AiProviderDtos.ProviderView save(Long userId, String providerCode, AiProviderDtos.UpsertRequest request) {
        AiProviderCatalog.Provider provider = requireProvider(providerCode);
        if (request == null) {
            throw new AiProviderValidationException("请求体不能为空");
        }
        String baseUrl = trimToEmpty(request.baseUrl());
        String model = trimToEmpty(request.model());
        String apiKey = trimToEmpty(request.apiKey());
        validateBaseUrl(baseUrl);
        validateModel(model);
        if (apiKey.length() > MAX_API_KEY_LENGTH) {
            throw new AiProviderValidationException("API Key 过长（最多 4096 个字符）");
        }
        // 即使编辑时留空 Key，也需要主密钥可用，避免保存出一个之后无法解密的配置。
        apiKeyCipher.requireAvailable();

        AiProviderRecord existing = aiProviderMapper.findByUserAndProvider(userId, provider.code());
        LocalDateTime now = LocalDateTime.now();
        if (existing == null) {
            if (apiKey.isEmpty()) {
                throw new AiProviderValidationException("新建模型配置时 API Key 不能为空");
            }
            String encrypted = apiKeyCipher.encrypt(apiKey);
            aiProviderMapper.insert(userId, provider.code(), baseUrl, model, encrypted,
                    AiProviderStatus.UNVERIFIED.name(), false, now, now);
        } else {
            String encrypted = apiKey.isEmpty() ? existing.encryptedApiKey() : apiKeyCipher.encrypt(apiKey);
            aiProviderMapper.updateConfig(existing.id(), userId, baseUrl, model, encrypted, now);
            userAiClientFactory.evict(existing.id());
        }

        AiProviderRecord saved = aiProviderMapper.findByUserAndProvider(userId, provider.code());
        if (saved == null) {
            throw new IllegalStateException("模型配置保存后读取失败，请稍后重试");
        }
        return AiProviderDtos.ProviderView.from(saved);
    }

    /**
     * 删除配置；若删的是默认配置，自动把剩余配置里最近更新的一条设为默认。
     */
    @Transactional
    public void delete(Long userId, String providerCode) {
        AiProviderCatalog.Provider provider = requireProvider(providerCode);
        aiProviderMapper.lockUser(userId);
        AiProviderRecord record = aiProviderMapper.findByUserAndProvider(userId, provider.code());
        if (record == null) {
            throw new AiProviderNotFoundException("尚未配置 " + provider.displayName());
        }
        aiProviderMapper.deleteByUserAndProvider(userId, provider.code());
        if (record.isActive()) {
            AiProviderRecord latest = aiProviderMapper.findLatestByUserId(userId);
            if (latest != null) {
                aiProviderMapper.activate(latest.id(), userId, LocalDateTime.now());
            }
        }
        userAiClientFactory.evict(record.id());
    }

    /**
     * 设为默认：事务内先锁用户行，再清空本人其他行并置位，保证每用户至多一个默认。
     */
    @Transactional
    public AiProviderDtos.ProviderView activate(Long userId, String providerCode) {
        AiProviderCatalog.Provider provider = requireProvider(providerCode);
        aiProviderMapper.lockUser(userId);
        AiProviderRecord record = aiProviderMapper.findByUserAndProvider(userId, provider.code());
        if (record == null) {
            throw new AiProviderNotFoundException("尚未配置 " + provider.displayName());
        }
        aiProviderMapper.clearActive(userId);
        aiProviderMapper.activate(record.id(), userId, LocalDateTime.now());
        userAiClientFactory.evict(record.id());
        AiProviderRecord active = aiProviderMapper.findByUserAndProvider(userId, provider.code());
        if (active == null) {
            throw new IllegalStateException("模型配置设为默认后读取失败，请稍后重试");
        }
        return AiProviderDtos.ProviderView.from(active);
    }

    /**
     * 用该配置发起一次极小探活调用（system「回复 ok」、maxTokens=8），并写 model_call。
     *
     * <p>Mock 模式下不读取、不解密 Key，直接走 MockAiClient 返回成功。
     * 上游调用失败时不抛异常，而是把配置状态置为 FAILED 并在响应中返回脱敏摘要。
     */
    public AiProviderDtos.TestResult test(Long userId, String providerCode) {
        AiProviderCatalog.Provider provider = requireProvider(providerCode);
        AiProviderRecord record = aiProviderMapper.findByUserAndProvider(userId, provider.code());
        if (record == null) {
            throw new AiProviderNotFoundException("尚未配置 " + provider.displayName());
        }
        AiRequest request = new AiRequest("回复 ok", "请回复 ok", AiPurpose.CONFIG_TEST,
                TEST_PROMPT_VERSION, 8, 0.0);
        long start = System.currentTimeMillis();
        String apiKey = null;
        boolean success = false;
        String message;
        try {
            AiClient client;
            if (aiClientRouter.isMockMode()) {
                client = aiClientRouter.resolveForUser(userId);
            } else {
                apiKey = apiKeyCipher.decrypt(record.encryptedApiKey());
                client = userAiClientFactory.create(record, apiKey);
            }
            AiResponse response = client.complete(request);
            success = true;
            modelCallRecorder.recordSuccess(userId, null, request, response);
            message = "连接成功";
        } catch (AiProviderConfigurationException e) {
            // 主密钥缺失/不匹配属于服务端配置问题，交给 ApiExceptionHandler 返回明确 ProblemDetail。
            throw e;
        } catch (RuntimeException e) {
            String safeMessage = AiProviderErrorSanitizer.sanitize(e.getMessage(), apiKey);
            modelCallRecorder.recordFailure(userId, null, request, record.provider(), record.model(),
                    System.currentTimeMillis() - start, safeMessage);
            log.warn("模型接入测试失败 userId={} provider={}: {}", userId, provider.code(), safeMessage);
            message = "连接失败：" + safeMessage;
        }

        LocalDateTime testedAt = LocalDateTime.now();
        String status = success ? AiProviderStatus.CONNECTED.name() : AiProviderStatus.FAILED.name();
        aiProviderMapper.updateTestResult(record.id(), userId, status, testedAt, testedAt);
        AiProviderRecord tested = aiProviderMapper.findByUserAndProvider(userId, provider.code());
        if (tested == null) {
            throw new AiProviderNotFoundException("模型配置已被删除");
        }
        return new AiProviderDtos.TestResult(success, message, AiProviderDtos.ProviderView.from(tested));
    }

    private AiProviderCatalog.Provider requireProvider(String providerCode) {
        AiProviderCatalog.Provider provider = AiProviderCatalog.find(providerCode);
        if (provider == null) {
            throw new AiProviderValidationException("不支持的模型供应商");
        }
        return provider;
    }

    private void validateBaseUrl(String baseUrl) {
        if (baseUrl.isEmpty()) {
            throw new AiProviderValidationException("Base URL 不能为空");
        }
        if (baseUrl.length() > 500) {
            throw new AiProviderValidationException("Base URL 不能超过 500 个字符");
        }
        try {
            URI uri = new URI(baseUrl);
            String scheme = uri.getScheme();
            if (scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new AiProviderValidationException("Base URL 必须是 http 或 https 地址");
            }
        } catch (URISyntaxException e) {
            throw new AiProviderValidationException("Base URL 格式不正确");
        }
    }

    private void validateModel(String model) {
        if (model.isEmpty()) {
            throw new AiProviderValidationException("模型名不能为空");
        }
        if (model.length() > 100) {
            throw new AiProviderValidationException("模型名不能超过 100 个字符");
        }
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
