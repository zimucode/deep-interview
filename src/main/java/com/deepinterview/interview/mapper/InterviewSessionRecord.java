package com.deepinterview.interview.mapper;

import java.time.LocalDateTime;

/**
 * interview_session 归档记录。字段顺序与 Mapper 查询列顺序一致。
 */
public record InterviewSessionRecord(
        Long id,
        Long userId,
        Long resumeId,
        Long skillTreeId,
        String direction,
        String difficulty,
        String status,
        String phase,
        String budgetJson,
        LocalDateTime startedAt,
        LocalDateTime endedAt,
        Long elapsedSeconds,
        int mainAsked,
        int followupUsed,
        int hintUsed,
        int modelCallCount,
        long tokenUsed,
        String endReason,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String resumeSnapshotJson) {
}
