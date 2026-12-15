package com.deepinterview.interview.mapper;

import java.time.LocalDateTime;

/**
 * turn_evaluation 归档记录。
 */
public record TurnEvaluationRecord(
        Long id,
        Long sessionId,
        Long turnId,
        Long planItemId,
        String hitPointsJson,
        String missedPointsJson,
        String evidenceJson,
        String signalsJson,
        String suggestedAction,
        String followupIntent,
        String schemaVersion,
        LocalDateTime createdAt,
        Integer score,
        String actionTaken) {
}
