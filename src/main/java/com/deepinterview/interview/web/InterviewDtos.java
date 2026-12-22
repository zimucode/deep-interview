package com.deepinterview.interview.web;

import com.deepinterview.interview.domain.InterviewBudget;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 模拟面试接口的请求/响应对象。
 */
public final class InterviewDtos {

    private InterviewDtos() {
    }

    public record Option(String value, String label) {
    }

    public record Mix(int basic, int project, int scenario, int concurrency) {
    }

    public record DifficultyOption(String value, String label, int questionCount,
                                   int difficultyBase, Mix mix) {
    }

    public record OptionsResponse(List<Option> directions, List<DifficultyOption> difficulties) {
    }

    public record SummaryResponse(
            Long id,
            String direction,
            String difficulty,
            String difficultyLabel,
            int questionCount,
            String status,
            String phase,
            String resumeName,
            LocalDateTime createdAt,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            Long elapsedSeconds,
            String endReason,
            boolean active) {
    }

    public record PlanItemOverview(
            int seq,
            String module,
            String knowledgePoint,
            String phase,
            String sourceType,
            String sourceRef,
            int expectedSeconds,
            int maxFollowups,
            boolean allowFollowUp) {
    }

    public record Progress(
            int mainAsked,
            int mainTotal,
            int followupsUsed,
            int hintUsed,
            Integer currentItemSeq,
            int currentItemHintUsed,
            int currentItemFollowupsUsed) {
    }

    public record Turn(
            Long id,
            int seq,
            Integer planItemSeq,
            String role,
            String turnType,
            String content,
            LocalDateTime createdAt,
            String followupDirection) {
    }

    public record DetailResponse(
            Long id,
            String direction,
            String difficulty,
            String difficultyLabel,
            String status,
            String phase,
            Long resumeId,
            String resumeName,
            int questionCount,
            LocalDateTime createdAt,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            Long elapsedSeconds,
            String endReason,
            InterviewBudget budget,
            List<PlanItemOverview> planOverview,
            Progress progress,
            List<Turn> turns,
            boolean busy) {
    }

    public record CreateRequest(Long resumeId, String direction, String difficulty, Long skillTreeId) {
    }

    public record TurnRequest(String clientMessageId, String content) {
    }
}
