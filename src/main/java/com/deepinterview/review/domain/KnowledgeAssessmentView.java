package com.deepinterview.review.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 知识证据带节点/计划项信息的只读视图（报告详情与复习页共用）。
 */
public record KnowledgeAssessmentView(
        Long id,
        Long reportId,
        Long sessionId,
        Long planItemId,
        Integer planItemSeq,
        Long knowledgeNodeId,
        String nodeCode,
        String nodeName,
        String outcome,
        Integer difficulty,
        int followupCount,
        boolean hintUsed,
        BigDecimal rubricHitRate,
        String gapsJson,
        String evidenceJson,
        LocalDateTime createdAt) {
}