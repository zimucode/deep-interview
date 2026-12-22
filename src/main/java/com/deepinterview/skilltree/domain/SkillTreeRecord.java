package com.deepinterview.skilltree.domain;

import java.time.LocalDateTime;

/**
 * skill_tree 表记录。userId 为空表示内置/全局树。
 */
public record SkillTreeRecord(
        Long id,
        Long userId,
        String direction,
        String level,
        String name,
        String schemaJson,
        String source,
        String status,
        int version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
