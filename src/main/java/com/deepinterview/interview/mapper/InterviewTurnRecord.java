package com.deepinterview.interview.mapper;

import java.time.LocalDateTime;

/**
 * interview_turn 归档记录。
 */
public record InterviewTurnRecord(
        Long id,
        Long sessionId,
        Long planItemId,
        int seq,
        String role,
        String turnType,
        String content,
        String clientMessageId,
        LocalDateTime createdAt,
        String followupDirection) {
}
