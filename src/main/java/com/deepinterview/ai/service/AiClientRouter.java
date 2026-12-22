package com.deepinterview.ai.service;

import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.mapper.AiProviderMapper;
import com.deepinterview.ai.mapper.AiProviderRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 按用户解析模型客户端，优先级固定为：
 * AI_MODE=mock 的 MockAiClient &gt; 用户默认配置 &gt; 应用级 AiClient。
 *
 * <p>所有用户触发的模型调用（简历解析、面试、报告）都通过本路由获取客户端。
 */
@Service
public class AiClientRouter {

    private final boolean mockMode;

    private final boolean applicationKeyConfigured;

    private final AiClient applicationAiClient;

    private final AiProviderMapper aiProviderMapper;

    private final ApiKeyCipher apiKeyCipher;

    private final UserAiClientFactory userAiClientFactory;

    public AiClientRouter(
            @Value("${app.ai.mode:real}") String mode,
            @Value("${spring.ai.openai.api-key:}") String applicationApiKey,
            AiClient applicationAiClient,
            AiProviderMapper aiProviderMapper,
            ApiKeyCipher apiKeyCipher,
            UserAiClientFactory userAiClientFactory) {
        this.mockMode = "mock".equalsIgnoreCase(mode);
        this.applicationKeyConfigured = isApplicationKeyConfigured(applicationApiKey);
        this.applicationAiClient = applicationAiClient;
        this.aiProviderMapper = aiProviderMapper;
        this.apiKeyCipher = apiKeyCipher;
        this.userAiClientFactory = userAiClientFactory;
    }

    /**
     * 解析某个用户当前应使用的模型客户端。
     */
    public AiClient resolveForUser(Long userId) {
        if (mockMode) {
            return applicationAiClient;
        }
        if (userId == null) {
            return applicationAiClient;
        }
        AiProviderRecord active = aiProviderMapper.findActiveByUserId(userId);
        if (active == null) {
            return applicationAiClient;
        }
        String apiKey = apiKeyCipher.decrypt(active.encryptedApiKey());
        return userAiClientFactory.create(active, apiKey);
    }

    /**
     * 同步入口的前置校验：没有可用模型时给出明确业务提示，避免异步任务中途才失败。
     *
     * <p>Mock 模式直接放行；其他模式只要本人有默认配置或应用级 Key 已配置就放行。
     */
    public void requireConfigured(Long userId) {
        if (mockMode) {
            return;
        }
        if (applicationKeyConfigured) {
            return;
        }
        if (userId != null && aiProviderMapper.findActiveByUserId(userId) != null) {
            return;
        }
        throw new AiProviderNotConfiguredException(
                "尚未配置可用的模型：请先在个人中心接入模型并设为默认后重试");
    }

    /**
     * 当前是否是 Mock 模式（Mock 模式测试连接直接走 MockAiClient）。
     */
    public boolean isMockMode() {
        return mockMode;
    }

    /**
     * 应用级 Key 为空或仍是 application.yml 的占位值时视为未配置。
     */
    private static boolean isApplicationKeyConfigured(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return false;
        }
        return !"not-configured".equalsIgnoreCase(apiKey.trim());
    }
}
