package com.deepinterview.report.mapper;

import java.time.LocalDateTime;

/**
 * report 表的归档记录。
 */
public record ReportRecord(
        Long id,
        Long sessionId,
        Long userId,
        String status,
        String summary,
        String technicalJson,
        String softSkillJson,
        String perQuestionJson,
        String improvementsJson,
        String completenessNote,
        String modelName,
        String promptVersion,
        String errorMessage,
        LocalDateTime generatedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
