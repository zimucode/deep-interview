package com.deepinterview.ai.model;

import java.time.LocalDateTime;

/**
 * 模型调用记录（对应 model_call 表）。
 */
public record ModelCall(
        Long id,
        Long userId,
        Long sessionId,
        String purpose,
        String provider,
        String model,
        String promptVersion,
        Integer requestTokens,
        Integer responseTokens,
        Integer latencyMs,
        java.math.BigDecimal estimatedCost,
        String status,
        String errorMessage,
        LocalDateTime createdAt) {
}
