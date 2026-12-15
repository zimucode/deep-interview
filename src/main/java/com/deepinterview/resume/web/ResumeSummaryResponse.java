package com.deepinterview.resume.web;

import java.time.LocalDateTime;

/**
 * 简历版本列表项。
 */
public record ResumeSummaryResponse(
        Long id,
        String name,
        String status,
        String sourceType,
        Long fileId,
        boolean hasRawText,
        boolean editable,
        String parseError,
        Long parentId,
        LocalDateTime confirmedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
