package com.deepinterview.report.mapper;

import java.time.LocalDateTime;

/**
 * report_job_step 表记录：逐题分析与整体汇总各自的执行结果。
 */
public record ReportJobStepRecord(
        Long id,
        Long sessionId,
        String stepKey,
        String status,
        int attempt,
        String resultJson,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
