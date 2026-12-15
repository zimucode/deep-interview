package com.deepinterview.resume.domain;

import java.time.LocalDateTime;

/**
 * 简历版本（对应 resume 表）。
 *
 * <p>字段顺序与 MyBatis 查询列顺序保持一致，MyBatis 按位置构造该 record。
 */
public record Resume(
        Long id,
        Long userId,
        String name,
        ResumeStatus status,
        ResumeSourceType sourceType,
        Long fileId,
        String rawText,
        String draftJson,
        String confirmedJson,
        String sectionsJson,
        Long parentId,
        LocalDateTime confirmedAt,
        String parseError,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
