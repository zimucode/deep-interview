package com.deepinterview.review.web;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 知识复习接口的响应对象。主视图为覆盖度 + 风险（未考察与薄弱优先）。
 */
public final class ReviewDtos {

    private ReviewDtos() {
    }

    /**
     * 节点简要：掌握度与证据计数。
     */
    public record NodeBrief(
            Long nodeId,
            String code,
            String name,
            String level,
            int sessionCount,
            int evidenceCount,
            Long lastSessionId) {
    }

    /**
     * 模块覆盖度。
     *
     * @param total      叶子节点总数
     * @param assessed   已有有效证据的节点数
     * @param mastered   已掌握节点数
     * @param weak       薄弱节点数
     * @param unassessed 未考察节点数
     */
    public record ModuleOverview(
            Long categoryId,
            String code,
            String name,
            int total,
            int assessed,
            int mastered,
            int weak,
            int unassessed,
            List<NodeBrief> nodes) {
    }

    public record OverviewResponse(
            Long treeId,
            String treeName,
            String direction,
            List<ModuleOverview> modules,
            List<NodeBrief> riskNodes) {
    }

    public record MasteryView(
            String level,
            int sessionCount,
            int evidenceCount,
            Long lastSessionId,
            LocalDateTime lastAssessedAt) {
    }

    /**
     * 证据来源：可跳回对应报告。
     */
    public record SourceView(
            Long sessionId,
            Long reportId,
            Integer planItemSeq,
            String outcome,
            BigDecimal rubricHitRate,
            List<Object> gaps,
            List<Object> evidence,
            LocalDateTime createdAt) {
    }

    public record NodeDetailResponse(
            Long nodeId,
            Long treeId,
            String code,
            String name,
            String nodeType,
            Map<String, Object> attrs,
            MasteryView mastery,
            List<SourceView> sources) {
    }
}