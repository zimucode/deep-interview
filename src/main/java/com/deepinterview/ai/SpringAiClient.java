package com.deepinterview.ai;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 真实模型调用（Spring AI 的 OpenAI 兼容客户端）。
 *
 * <p>只做「发请求 + 取回文本 + 记录用量」，不关心业务语义。
 * 面向所有 OpenAI 兼容端点：OpenAI、DeepSeek、MiniMax、硅基流动等。
 */
@Component
@ConditionalOnProperty(name = "app.ai.mode", havingValue = "real", matchIfMissing = true)
public class SpringAiClient implements AiClient {

    private static final Logger log = LoggerFactory.getLogger(SpringAiClient.class);

    private final ChatClient chatClient;
    private final String model;
    private final String provider;
    private final double defaultTemperature;
    private final int defaultMaxTokens;

    public SpringAiClient(
            ChatClient.Builder chatClientBuilder,
            @Value("${spring.ai.openai.chat.model:gpt-4.1-mini}") String model,
            @Value("${spring.ai.openai.base-url:https://api.openai.com}") String baseUrl,
            @Value("${app.ai.temperature:0.2}") double defaultTemperature,
            @Value("${app.ai.max-tokens:4096}") int defaultMaxTokens) {
        this.chatClient = chatClientBuilder.build();
        this.model = model;
        this.provider = providerOf(baseUrl);
        this.defaultTemperature = defaultTemperature;
        this.defaultMaxTokens = defaultMaxTokens;
    }

    @Override
    public AiResponse complete(AiRequest request) {
        long start = System.currentTimeMillis();
        try {
            ChatResponse response = chatClient.prompt()
                    .options(OpenAiChatOptions.builder()
                            .model(model)
                            .temperature(request.temperature() != null ? request.temperature() : defaultTemperature)
                            .maxTokens(request.maxTokens() != null ? request.maxTokens() : defaultMaxTokens))
                    .system(request.systemPrompt())
                    .user(request.userPrompt())
                    .call()
                    .chatResponse();
            String content = extractText(response);
            long latency = System.currentTimeMillis() - start;
            return new AiResponse(content, model, provider,
                    promptTokens(response), completionTokens(response), latency);
        } catch (RuntimeException e) {
            long latency = System.currentTimeMillis() - start;
            log.warn("模型调用失败 purpose={} model={} latency={}ms: {}",
                    request.purpose(), model, latency, e.getMessage());
            throw new AiCallException("模型调用失败：" + e.getMessage(), e);
        }
    }

    @Override
    public AiResponse stream(AiRequest request, Consumer<String> onDelta) {
        long start = System.currentTimeMillis();
        try {
            StringBuilder content = new StringBuilder();
            AtomicReference<ChatResponse> last = new AtomicReference<>();
            chatClient.prompt()
                    .options(OpenAiChatOptions.builder()
                            .model(model)
                            .temperature(request.temperature() != null ? request.temperature() : defaultTemperature)
                            .maxTokens(request.maxTokens() != null ? request.maxTokens() : defaultMaxTokens))
                    .system(request.systemPrompt())
                    .user(request.userPrompt())
                    .stream()
                    .chatResponse()
                    .doOnNext(chunk -> {
                        String delta = extractText(chunk);
                        if (delta != null && !delta.isEmpty()) {
                            content.append(delta);
                            if (onDelta != null) {
                                onDelta.accept(delta);
                            }
                        }
                        last.set(chunk);
                    })
                    .blockLast();
            long latency = System.currentTimeMillis() - start;
            ChatResponse finalResponse = last.get();
            return new AiResponse(content.toString(), model, provider,
                    promptTokens(finalResponse), completionTokens(finalResponse), latency);
        } catch (RuntimeException e) {
            long latency = System.currentTimeMillis() - start;
            log.warn("模型流式调用失败 purpose={} model={} latency={}ms: {}",
                    request.purpose(), model, latency, e.getMessage());
            throw new AiCallException("模型调用失败：" + e.getMessage(), e);
        }
    }

    @Override
    public String modelName() {
        return model;
    }

    @Override
    public String providerName() {
        return provider;
    }

    private String extractText(ChatResponse response) {
        if (response == null || response.getResult() == null) {
            return null;
        }
        Object output = response.getResult().getOutput();
        if (output instanceof org.springframework.ai.chat.messages.Message message) {
            return message.getText();
        }
        return response.getResult().getOutput() != null ? response.getResult().getOutput().toString() : null;
    }

    private Integer promptTokens(ChatResponse response) {
        try {
            if (response.getMetadata() != null && response.getMetadata().getUsage() != null) {
                Integer value = response.getMetadata().getUsage().getPromptTokens();
                return value == null ? null : value;
            }
        } catch (RuntimeException ignored) {
            // 不同供应商返回的用量字段不一致，取不到就算了
        }
        return null;
    }

    private Integer completionTokens(ChatResponse response) {
        try {
            if (response.getMetadata() != null && response.getMetadata().getUsage() != null) {
                Integer value = response.getMetadata().getUsage().getCompletionTokens();
                return value == null ? null : value;
            }
        } catch (RuntimeException ignored) {
            // 同上
        }
        return null;
    }

    /**
     * 从 base-url 推断供应商名，便于在调用记录里区分。
     */
    static String providerOf(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "unknown";
        }
        try {
            String host = URI.create(baseUrl).getHost();
            if (host == null) {
                return "unknown";
            }
            if (host.contains("minimax")) {
                return "minimax";
            }
            if (host.contains("deepseek")) {
                return "deepseek";
            }
            if (host.contains("openai")) {
                return "openai";
            }
            if (host.contains("siliconflow")) {
                return "siliconflow";
            }
            return host;
        } catch (RuntimeException e) {
            return "unknown";
        }
    }
}
