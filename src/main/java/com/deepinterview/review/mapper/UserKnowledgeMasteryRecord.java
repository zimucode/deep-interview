package com.deepinterview.review.mapper;

import java.time.LocalDateTime;

/**
 * user_knowledge_mastery 表记录：用户×节点掌握度。
 *
 * <p>session_count 为独立面试场数，evidence_count 为有效证据题数，口径不同。
 */
public record UserKnowledgeMasteryRecord(
        Long id,
        Long userId,
        Long knowledgeNodeId,
        String level,
        int evidenceCount,
        int sessionCount,
        Long lastSessionId,
        LocalDateTime lastAssessedAt,
        LocalDateTime updatedAt) {
}