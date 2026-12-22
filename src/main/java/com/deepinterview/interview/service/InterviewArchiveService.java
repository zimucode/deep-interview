package com.deepinterview.interview.service;

import com.deepinterview.interview.domain.InterviewState;
import com.deepinterview.interview.mapper.InterviewArchiveMapper;
import com.deepinterview.interview.mapper.InterviewPlanItemRecord;
import com.deepinterview.interview.mapper.InterviewSessionRecord;
import com.deepinterview.interview.mapper.InterviewTurnRecord;
import com.deepinterview.interview.mapper.TurnEvaluationRecord;
import com.deepinterview.common.event.InterviewArchivedEvent;
import com.deepinterview.common.event.InterviewDeletedEvent;
import com.deepinterview.review.mapper.KnowledgeAssessmentMapper;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 面试结束后的 MySQL 归档：一次事务写 session / plan item / turn / evaluation。
 */
@Service
public class InterviewArchiveService {

    private final InterviewArchiveMapper mapper;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final KnowledgeAssessmentMapper knowledgeAssessmentMapper;

    public InterviewArchiveService(InterviewArchiveMapper mapper, ObjectMapper objectMapper,
                                   ApplicationEventPublisher eventPublisher,
                                   KnowledgeAssessmentMapper knowledgeAssessmentMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.knowledgeAssessmentMapper = knowledgeAssessmentMapper;
    }

    /**
     * 归档活动态，重复调用幂等（已存在直接返回）。
     */
    @Transactional
    public void archive(InterviewState state) {
        if (mapper.findSessionByIdAndUserId(state.sessionId, state.userId) != null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime updatedAt = state.endedAt != null ? state.endedAt : now;
        String snapshotJson = snapshotJson(state);
        InterviewSessionRecord session = new InterviewSessionRecord(
                state.sessionId, state.userId, state.resumeId, state.skillTreeId, state.direction, state.difficulty,
                state.status == null ? "FINISHED" : state.status.name(),
                state.phase == null ? null : state.phase.name(),
                writeJson(state.budget), state.startedAt, state.endedAt,
                state.elapsedSeconds != null ? state.elapsedSeconds : state.computeElapsedSeconds(now),
                state.mainAsked, state.followupUsed, state.hintUsed, state.modelCallCount, state.tokenUsed,
                state.endReason, state.createdAt, updatedAt, snapshotJson);
        mapper.insertSession(session);

        Map<Integer, Long> planIds = new HashMap<>();
        for (InterviewState.PlanItemState item : state.plan) {
            mapper.insertPlanItem(new InterviewPlanItemRecord(
                    null, state.sessionId, item.seq,
                    item.phase, item.sourceType, item.sourceRef, item.questionIntent,
                    writeJson(item.rubric), item.expectedSeconds, item.maxFollowUp,
                    item.status == null ? "PENDING" : item.status.name(),
                    item.module, item.knowledgePoint, item.knowledgeNodeId, item.difficulty, item.allowFollowUp,
                    writeJson(item.followUpPool)));
            Long planId = mapper.lastInsertId();
            if (planId != null) {
                planIds.put(item.seq, planId);
            }
        }

        Map<Integer, Long> turnIds = new HashMap<>();
        for (InterviewState.TurnState turn : state.turns) {
            Long planId = turn.planItemSeq == null ? null : planIds.get(turn.planItemSeq);
            mapper.insertTurn(new InterviewTurnRecord(
                    null, state.sessionId, planId, turn.seq,
                    turn.role == null ? "SYSTEM" : turn.role.name(),
                    turn.turnType == null ? "QUESTION" : turn.turnType.name(),
                    turn.content, turn.clientMessageId,
                    turn.createdAt == null ? now : turn.createdAt, turn.followupDirection));
            Long turnId = mapper.lastInsertId();
            if (turnId != null) {
                turnIds.put(turn.seq, turnId);
            }
        }

        for (InterviewState.EvaluationState evaluation : state.evaluations) {
            Long turnId = turnIds.get(evaluation.turnSeq);
            Long planId = evaluation.planItemSeq == null ? null : planIds.get(evaluation.planItemSeq);
            mapper.insertEvaluation(new TurnEvaluationRecord(
                    null, state.sessionId, turnId, planId,
                    evaluation.hitPointsJson, evaluation.missedPointsJson,
                    evaluation.evidenceJson, evaluation.signalsJson,
                    evaluation.suggestedAction, evaluation.suggestedDirection,
                    evaluation.schemaVersion == null ? "interview.eval.v1" : evaluation.schemaVersion,
                    evaluation.createdAt == null ? now : evaluation.createdAt,
                    evaluation.score, evaluation.actionTaken));
        }
        eventPublisher.publishEvent(new InterviewArchivedEvent(state.userId, state.sessionId));
    }

    private String snapshotJson(InterviewState state) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("resumeId", state.resumeId);
        snapshot.put("resumeName", state.resumeName);
        snapshot.put("content", state.resumeSnapshot);
        return writeJson(snapshot);
    }

    private String writeJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException e) {
            throw new IllegalStateException("面试归档 JSON 序列化失败", e);
        }
    }

    @Transactional
    public boolean deleteArchived(Long userId, Long sessionId) {
        InterviewSessionRecord record = mapper.findSessionByIdAndUserId(sessionId, userId);
        if (record == null) {
            return false;
        }
        // 证据随报告级联删除；先记下受影响节点，提交后重算掌握度。
        List<Long> nodeIds = knowledgeAssessmentMapper.findNodeIdsBySessionId(sessionId);
        mapper.clearModelCallSession(sessionId);
        boolean deleted = mapper.deleteSessionByIdAndUserId(sessionId, userId) > 0;
        if (deleted && !nodeIds.isEmpty()) {
            InterviewDeletedEvent event = new InterviewDeletedEvent(userId, sessionId, nodeIds);
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        eventPublisher.publishEvent(event);
                    }
                });
            } else {
                eventPublisher.publishEvent(event);
            }
        }
        return deleted;
    }

    public InterviewSessionRecord find(Long userId, Long sessionId) {
        return mapper.findSessionByIdAndUserId(sessionId, userId);
    }

    /**
     * 按 id 读取归档会话（报告任务内部使用，不做用户过滤；报告接口另有归属校验）。
     */
    public InterviewSessionRecord findById(Long sessionId) {
        return mapper.findSessionById(sessionId);
    }

    public List<InterviewSessionRecord> list(Long userId) {
        return mapper.findSessionsByUserId(userId);
    }

    public List<InterviewPlanItemRecord> planItems(Long sessionId) {
        return mapper.findPlanItemsBySessionId(sessionId);
    }

    public List<InterviewTurnRecord> turns(Long sessionId) {
        return mapper.findTurnsBySessionId(sessionId);
    }

    /**
     * 该场面试的逐轮评估（报告模块只读使用）。
     */
    public List<TurnEvaluationRecord> evaluations(Long sessionId) {
        return mapper.findEvaluationsBySessionId(sessionId);
    }

    /**
     * 已归档的会话 id（报告模块补偿扫描用：找出还没有报告的面试）。
     */
    public List<Long> archivedSessionIds() {
        return mapper.findArchivedSessionIds();
    }

    public String resumeName(InterviewSessionRecord record) {
        if (record == null || record.resumeSnapshotJson() == null) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(record.resumeSnapshotJson());
            JsonNode name = node.get("resumeName");
            return name == null || name.isNull() ? null : name.asText();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
