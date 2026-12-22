package com.deepinterview.interview.domain;

import com.deepinterview.resume.domain.ResumeContent;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 面试进行中的工作副本（存于 Redis）。
 *
 * <p>字段都是公开的，方便 Jackson 直接序列化/反序列化；结束后由
 * {@code InterviewArchiveService} 拆成 MySQL 的 session / plan item / turn / evaluation。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class InterviewState {

    public Long sessionId;
    public Long userId;
    public int version;
    public boolean processing;

    public InterviewStatus status;
    public InterviewPhase phase;
    public String direction;
    public String difficulty;

    public Long resumeId;
    public String resumeName;
    public ResumeContent resumeSnapshot;
    public Long skillTreeId;
    public InterviewBudget budget;

    public List<PlanItemState> plan = new ArrayList<>();
    public int currentItemSeq;
    public int followUpCount;
    public List<String> askedQuestions = new ArrayList<>();

    public List<TurnState> turns = new ArrayList<>();
    public List<EvaluationState> evaluations = new ArrayList<>();

    public int mainAsked;
    public int followupUsed;
    public int hintUsed;
    public int modelCallCount;
    public long tokenUsed;

    public LocalDateTime createdAt;
    public LocalDateTime startedAt;
    public LocalDateTime endedAt;
    public Long elapsedSeconds;
    public String endReason;

    public PlanItemState currentItem() {
        for (PlanItemState item : plan) {
            if (item.seq == currentItemSeq) {
                return item;
            }
        }
        return null;
    }

    public PlanItemState itemBySeq(int seq) {
        for (PlanItemState item : plan) {
            if (item.seq == seq) {
                return item;
            }
        }
        return null;
    }

    public int nextTurnSeq() {
        int max = 0;
        for (TurnState turn : turns) {
            if (turn.seq > max) {
                max = turn.seq;
            }
        }
        return max + 1;
    }

    public int nextPlanSeq() {
        int max = 0;
        for (PlanItemState item : plan) {
            if (item.seq > max) {
                max = item.seq;
            }
        }
        return max + 1;
    }

    public TurnState findTurnByClientMessageId(String clientMessageId) {
        if (clientMessageId == null) {
            return null;
        }
        for (TurnState turn : turns) {
            if (clientMessageId.equals(turn.clientMessageId)) {
                return turn;
            }
        }
        return null;
    }

    public int currentItemFollowupsUsed() {
        int count = 0;
        for (TurnState turn : turns) {
            if (Integer.valueOf(currentItemSeq).equals(turn.planItemSeq)
                    && turn.turnType == TurnType.FOLLOW_UP
                    && turn.role == TurnRole.INTERVIEWER) {
                count++;
            }
        }
        return count;
    }

    public int currentItemHintUsed() {
        int count = 0;
        for (TurnState turn : turns) {
            if (Integer.valueOf(currentItemSeq).equals(turn.planItemSeq)
                    && turn.turnType == TurnType.HINT) {
                count++;
            }
        }
        return count;
    }

    /**
     * 进行中返回动态用时；已结束返回固定用时。
     */
    public Long computeElapsedSeconds(LocalDateTime now) {
        if (startedAt == null) {
            return null;
        }
        LocalDateTime end = endedAt != null ? endedAt : now;
        long seconds = Duration.between(startedAt, end).getSeconds();
        return Math.max(0, seconds);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PlanItemState {
        public int seq;
        public String module;
        public String knowledgePoint;
        public Long knowledgeNodeId;
        public String questionIntent;
        public int difficulty;
        public boolean allowFollowUp;
        public int maxFollowUp;
        public List<String> followUpPool = new ArrayList<>();
        public String sourceType;
        public String sourceRef;
        public int expectedSeconds;
        public PlanRubric rubric;
        public String phase;
        public PlanItemStatus status = PlanItemStatus.PENDING;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TurnState {
        public int seq;
        public Integer planItemSeq;
        public TurnRole role;
        public TurnType turnType;
        public String content;
        public String clientMessageId;
        public LocalDateTime createdAt;
        public String followupDirection;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EvaluationState {
        public int turnSeq;
        public Integer planItemSeq;
        public Integer score;
        public String suggestedAction;
        public String suggestedDirection;
        public String hitPointsJson;
        public String missedPointsJson;
        public String evidenceJson;
        public String signalsJson;
        public String actionTaken;
        public String schemaVersion;
        public String conductSeverity;
        public String conductReason;
        public String conductQuote;
        public Integer conductEvidenceTurnSeq;
        public LocalDateTime createdAt;
    }
}
