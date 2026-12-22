package com.deepinterview.ai.mapper;

import java.time.LocalDateTime;

/**
 * user_ai_provider 表记录。
 *
 * <p>encryptedApiKey 是 AES-GCM 密文的 base64 文本，不是明文；toString 也不输出该字段。
 */
public record AiProviderRecord(
        Long id,
        Long userId,
        String provider,
        String baseUrl,
        String model,
        String encryptedApiKey,
        String status,
        LocalDateTime lastTestedAt,
        boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    @Override
    public String toString() {
        return "AiProviderRecord[id=" + id
                + ", userId=" + userId
                + ", provider=" + provider
                + ", baseUrl=" + baseUrl
                + ", model=" + model
                + ", encryptedApiKey=<redacted>"
                + ", status=" + status
                + ", lastTestedAt=" + lastTestedAt
                + ", isActive=" + isActive
                + ", createdAt=" + createdAt
                + ", updatedAt=" + updatedAt + "]";
    }
}
