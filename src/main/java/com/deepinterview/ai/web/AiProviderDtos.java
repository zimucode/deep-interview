package com.deepinterview.ai.web;

import com.deepinterview.ai.mapper.AiProviderRecord;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;

/**
 * 模型接入接口的请求/响应 DTO。
 *
 * <p>响应只暴露 hasKey，不包含加密后的 Key，更不会包含明文。
 */
public final class AiProviderDtos {

    private AiProviderDtos() {
    }

    /**
     * 本人的一条模型配置。
     */
    public record ProviderView(
            String provider,
            String baseUrl,
            String model,
            String status,
            @JsonProperty("isActive") boolean isActive,
            LocalDateTime lastTestedAt,
            @JsonProperty("hasKey") boolean hasKey) {

        public static ProviderView from(AiProviderRecord record) {
            if (record == null) {
                return null;
            }
            return new ProviderView(
                    record.provider(),
                    record.baseUrl(),
                    record.model(),
                    record.status(),
                    record.isActive(),
                    record.lastTestedAt(),
                    record.encryptedApiKey() != null && !record.encryptedApiKey().isBlank());
        }
    }

    /**
     * 新增或修改配置的请求。编辑时 apiKey 留空表示沿用旧密文。
     */
    public record UpsertRequest(String baseUrl, String model, String apiKey) {
    }

    /**
     * 测试连接的结果：HTTP 成功执行测试即返回 200，success 表示连接本身是否通过，
     * message 是经过脱敏的结果摘要。
     */
    public record TestResult(boolean success, String message, ProviderView provider) {
    }
}
