package com.deepinterview.resume.web;

import com.deepinterview.resume.domain.ResumeContent;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 简历版本详情：包含原文与结构化内容。
 */
public record ResumeDetailResponse(
        Long id,
        String name,
        String status,
        String sourceType,
        Long fileId,
        String rawText,
        ResumeContent draft,
        ResumeContent confirmed,
        List<ResumeSectionResponse> sections,
        boolean editable,
        String parseError,
        Long parentId,
        LocalDateTime confirmedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
