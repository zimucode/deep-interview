package com.deepinterview.interview.mapper;

/**
 * interview_plan_item 归档记录。
 */
public record InterviewPlanItemRecord(
        Long id,
        Long sessionId,
        int seq,
        String phase,
        String sourceType,
        String sourceRef,
        String goal,
        String rubricJson,
        int expectedSeconds,
        int maxFollowups,
        String status,
        String module,
        String knowledgePoint,
        Long knowledgeNodeId,
        Integer difficulty,
        Boolean allowFollowUp,
        String followUpPoolJson) {
}
