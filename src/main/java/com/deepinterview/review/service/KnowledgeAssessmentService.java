package com.deepinterview.review.service;

import com.deepinterview.common.event.InterviewDeletedEvent;
import com.deepinterview.common.event.ReportGeneratedEvent;
import com.deepinterview.interview.mapper.InterviewPlanItemRecord;
import com.deepinterview.interview.mapper.InterviewSessionRecord;
import com.deepinterview.interview.mapper.InterviewTurnRecord;
import com.deepinterview.interview.mapper.TurnEvaluationRecord;
import com.deepinterview.interview.service.InterviewArchiveService;
import com.deepinterview.report.domain.AggregatedQuestion;
import com.deepinterview.report.mapper.ReportMapper;
import com.deepinterview.report.mapper.ReportRecord;
import com.deepinterview.report.service.EvaluationAggregator;
import com.deepinterview.report.service.ReportGenerator;
import com.deepinterview.review.domain.KnowledgeAssessmentView;
import com.deepinterview.review.mapper.KnowledgeAssessmentMapper;
import com.deepinterview.review.mapper.KnowledgeAssessmentRecord;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 知识证据服务：报告成功后把聚合事实落成「单场单题」证据，并触发掌握度重算。
 *
 * <p>outcome 口径：未作答/跳过/用过提示 → UNASSESSED（不计掌握度）；
 * 表示不会或零命中 → FAIL；全命中且均分 ≥4 → STRONG_PASS；命中率 ≥0.6 → PASS；其余 PARTIAL。
 * 无评分点的题按均分降级判定。
 */
@Service
public class KnowledgeAssessmentService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeAssessmentService.class);

    private final InterviewArchiveService archiveService;
    private final EvaluationAggregator aggregator;
    private final KnowledgeAssessmentMapper assessmentMapper;
    private final MasteryService masteryService;
    private final ReportMapper reportMapper;
    private final ObjectMapper objectMapper;

    public KnowledgeAssessmentService(InterviewArchiveService archiveService,
                                      EvaluationAggregator aggregator,
                                      KnowledgeAssessmentMapper assessmentMapper,
                                      MasteryService masteryService,
                                      ReportMapper reportMapper,
                                      ObjectMapper objectMapper) {
        this.archiveService = archiveService;
        this.aggregator = aggregator;
        this.assessmentMapper = assessmentMapper;
        this.masteryService = masteryService;
        this.reportMapper = reportMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 报告生成成功 → 生成证据。失败只记日志，不影响已落库的报告。
     */
    @EventListener
    public void onReportGenerated(ReportGeneratedEvent event) {
        try {
            assessReport(event.userId(), event.sessionId(), event.reportId());
        } catch (RuntimeException e) {
            log.warn("知识证据生成失败 sessionId={}: {}", event.sessionId(), e.getMessage());
        }
    }

    /**
     * 删除面试 → 证据已级联删除，重算受影响节点。
     */
    @EventListener
    public void onInterviewDeleted(InterviewDeletedEvent event) {
        try {
            masteryService.recompute(event.userId(), event.nodeIds());
        } catch (RuntimeException e) {
            log.warn("删除面试后掌握度重算失败 sessionId={}: {}", event.sessionId(), e.getMessage());
        }
    }

    /**
     * 由聚合事实生成单场证据（幂等：先清本场旧证据再写）。
     */
    @Transactional
    public void assessReport(Long userId, Long sessionId, Long reportId) {
        InterviewSessionRecord session = archiveService.findById(sessionId);
        if (session == null) {
            return;
        }
        if (reportId == null) {
            ReportRecord report = reportMapper.findReportBySessionId(sessionId);
            if (report == null) {
                return;
            }
            reportId = report.id();
        }
        List<InterviewPlanItemRecord> planItems = archiveService.planItems(sessionId);
        List<InterviewTurnRecord> turns = archiveService.turns(sessionId);
        List<TurnEvaluationRecord> evaluations = archiveService.evaluations(sessionId);
        Map<Long, List<String>> corePoints = ReportGenerator.corePointsOf(planItems, objectMapper);
        List<AggregatedQuestion> aggregated = aggregator.aggregate(planItems, turns, evaluations, corePoints);

        Map<Integer, InterviewPlanItemRecord> itemBySeq = new LinkedHashMap<>();
        for (InterviewPlanItemRecord item : planItems) {
            itemBySeq.put(item.seq(), item);
        }

        assessmentMapper.deleteBySessionId(sessionId);
        Set<Long> nodeIds = new LinkedHashSet<>();
        for (AggregatedQuestion question : aggregated) {
            InterviewPlanItemRecord item = itemBySeq.get(question.planItemSeq());
            if (item == null || item.knowledgeNodeId() == null) {
                continue;
            }
            boolean hintUsed = hasTurn(turns, item.id(), "HINT");
            int followupCount = countTurns(turns, item.id(), "FOLLOW_UP");
            boolean skipped = "SKIPPED".equals(item.status());
            String outcome = outcome(question, hintUsed, skipped);
            BigDecimal hitRate = question.corePoints().isEmpty() ? null
                    : BigDecimal.valueOf(question.hitPoints().size())
                    .divide(BigDecimal.valueOf(question.corePoints().size()), 4, RoundingMode.HALF_UP);
            assessmentMapper.insert(new KnowledgeAssessmentRecord(
                    null, reportId, sessionId, item.id(), item.knowledgeNodeId(), outcome,
                    item.difficulty(), followupCount, hintUsed, hitRate,
                    writeJson(question.missedPoints()), writeJson(question.evidence()), null));
            nodeIds.add(item.knowledgeNodeId());
        }
        masteryService.recompute(userId, nodeIds);
    }

    /**
     * 报告详情的「知识掌握情况」区块数据。
     */
    public List<Map<String, Object>> listForSession(Long sessionId) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (KnowledgeAssessmentView view : assessmentMapper.findViewsBySessionId(sessionId)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("planItemSeq", view.planItemSeq());
            item.put("knowledgeNodeId", view.knowledgeNodeId());
            item.put("nodeCode", view.nodeCode());
            item.put("nodeName", view.nodeName());
            item.put("outcome", view.outcome());
            item.put("difficulty", view.difficulty());
            item.put("followupCount", view.followupCount());
            item.put("hintUsed", view.hintUsed());
            item.put("rubricHitRate", view.rubricHitRate());
            item.put("gaps", readJson(view.gapsJson()));
            item.put("evidence", readJson(view.evidenceJson()));
            result.add(item);
        }
        return result;
    }

    private String outcome(AggregatedQuestion question, boolean hintUsed, boolean skipped) {
        if (!question.answered() || hintUsed || skipped) {
            return "UNASSESSED";
        }
        if (question.corePoints().isEmpty()) {
            Integer score = question.score();
            if (score == null) {
                return "PARTIAL";
            }
            return score >= 4 ? "STRONG_PASS" : score >= 3 ? "PASS" : "PARTIAL";
        }
        double hitRate = question.hitPoints().size() / (double) question.corePoints().size();
        if (question.dontKnow() || hitRate == 0) {
            return "FAIL";
        }
        if (hitRate == 1 && question.score() != null && question.score() >= 4) {
            return "STRONG_PASS";
        }
        return hitRate >= 0.6 ? "PASS" : "PARTIAL";
    }

    private boolean hasTurn(List<InterviewTurnRecord> turns, Long planItemId, String turnType) {
        return countTurns(turns, planItemId, turnType) > 0;
    }

    private int countTurns(List<InterviewTurnRecord> turns, Long planItemId, String turnType) {
        int count = 0;
        for (InterviewTurnRecord turn : turns) {
            if (planItemId.equals(turn.planItemId()) && turnType.equals(turn.turnType())) {
                count++;
            }
        }
        return count;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException e) {
            throw new IllegalStateException("知识证据 JSON 序列化失败", e);
        }
    }

    private Object readJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, List.class);
        } catch (RuntimeException e) {
            return List.of();
        }
    }
}