package com.deepinterview.report.mapper;

import java.time.LocalDateTime;

/**
 * report_job 表记录：一场面试一条持久化生成任务。
 */
public record ReportJobRecord(
        Long id,
        Long sessionId,
        String status,
        int attempt,
        int maxAttempt,
        LocalDateTime nextRunAt,
        LocalDateTime lockedAt,
        String lockedBy,
        String lastError,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
