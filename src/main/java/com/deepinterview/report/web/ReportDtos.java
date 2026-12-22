package com.deepinterview.report.web;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 报告接口的请求/响应对象。
 */
public final class ReportDtos {

    private ReportDtos() {
    }

    /**
     * 历史列表条目。
     */
    public record SummaryResponse(
            Long sessionId,
            String direction,
            String difficulty,
            String resumeName,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            Long elapsedSeconds,
            String endReason,
            String status,
            String completenessNote,
            LocalDateTime generatedAt,
            boolean retryable) {
    }

    /**
     * 报告详情。
     *
     * @param content   报告正文：summary / technical / softSkills / perQuestion / improvements
     * @param knowledge 知识掌握情况：绑定了知识节点的逐题证据（未绑树时为空数组）
     */
    public record DetailResponse(
            Long sessionId,
            String direction,
            String difficulty,
            String resumeName,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            Long elapsedSeconds,
            String endReason,
            String status,
            String errorMessage,
            String completenessNote,
            LocalDateTime generatedAt,
            String modelName,
            String promptVersion,
            Map<String, Object> content,
            List<Map<String, Object>> knowledge) {
    }

    /**
     * 报告正文分块，便于前端按区块渲染。
     */
    public record ContentResponse(
            String summary,
            List<Map<String, Object>> technical,
            List<Map<String, Object>> softSkills,
            List<Map<String, Object>> perQuestion,
            List<Map<String, Object>> improvements) {
    }
}
