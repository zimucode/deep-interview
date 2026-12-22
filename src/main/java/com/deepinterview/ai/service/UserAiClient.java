package com.deepinterview.ai.service;

import com.deepinterview.ai.AiCallException;
import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.AiRequest;
import com.deepinterview.ai.AiResponse;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.openai.OpenAiChatOptions;

/**
 * 用户个人配置构造出的 OpenAI 兼容 AiClient。
 *
 * <p>只被 {@link UserAiClientFactory} 创建；密钥只保留在内存中的 ChatClient 配置里，
 * 日志与异常消息统一经过脱敏。实现结构与现有 SpringAiClient 一致，便于后续接入路由。
 */
final class UserAiClient implements AiClient {

    private final ChatClient chatClient;

    private final String model;

    private final String provider;

    private final double defaultTemperature;

    private final int defaultMaxTokens;

    private final String apiKey;

    UserAiClient(ChatClient chatClient, String provider, String model,
                 double defaultTemperature, int defaultMaxTokens, String apiKey) {
        this.chatClient = chatClient;
        this.provider = provider;
        this.model = model;
        this.defaultTemperature = defaultTemperature;
        this.defaultMaxTokens = defaultMaxTokens;
        this.apiKey = apiKey;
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
            throw new AiCallException("模型调用失败："
                    + AiProviderErrorSanitizer.sanitize(e.getMessage(), apiKey));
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
            throw new AiCallException("模型调用失败："
                    + AiProviderErrorSanitizer.sanitize(e.getMessage(), apiKey));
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
        return output != null ? output.toString() : null;
    }

    private Integer promptTokens(ChatResponse response) {
        try {
            if (response != null && response.getMetadata() != null && response.getMetadata().getUsage() != null) {
                Integer value = response.getMetadata().getUsage().getPromptTokens();
                return value == null ? null : value;
            }
        } catch (RuntimeException ignored) {
            // 不同供应商返回的用量字段不一致，取不到就算
        }
        return null;
    }

    private Integer completionTokens(ChatResponse response) {
        try {
            if (response != null && response.getMetadata() != null && response.getMetadata().getUsage() != null) {
                Integer value = response.getMetadata().getUsage().getCompletionTokens();
                return value == null ? null : value;
            }
        } catch (RuntimeException ignored) {
            // 同上
        }
        return null;
    }
}
