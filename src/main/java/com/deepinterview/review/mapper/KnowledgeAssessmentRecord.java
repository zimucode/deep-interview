package com.deepinterview.review.mapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * report_knowledge_assessment 表记录：单场单题的知识证据。
 */
public record KnowledgeAssessmentRecord(
        Long id,
        Long reportId,
        Long sessionId,
        Long planItemId,
        Long knowledgeNodeId,
        String outcome,
        Integer difficulty,
        int followupCount,
        boolean hintUsed,
        BigDecimal rubricHitRate,
        String gapsJson,
        String evidenceJson,
        LocalDateTime createdAt) {
}