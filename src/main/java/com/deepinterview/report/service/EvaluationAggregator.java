package com.deepinterview.report.service;

import com.deepinterview.interview.ai.TurnEvaluationDraft;
import com.deepinterview.interview.mapper.InterviewPlanItemRecord;
import com.deepinterview.interview.mapper.InterviewTurnRecord;
import com.deepinterview.interview.mapper.TurnEvaluationRecord;
import com.deepinterview.report.domain.AggregatedQuestion;
import com.deepinterview.report.domain.ReportEvidence;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 报告聚合器：把面试逐轮评估（interview.eval.v2）按题聚合成结构化事实。
 *
 * <p>纯 Java，无模型调用。命中/漏报/证据/信号全部来自已落库的评估，
 * 证据仍按「空白归一化子串匹配候选人原话」二次校验，非法即丢弃。
 */
@Service
public class EvaluationAggregator {

    private static final Logger log = LoggerFactory.getLogger(EvaluationAggregator.class);

    private final ObjectMapper objectMapper;

    public EvaluationAggregator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 按题聚合评估。
     *
     * @param planItems          归档计划项
     * @param turns              归档轮次
     * @param evaluations        归档逐轮评估
     * @param corePointsByPlanId 计划项 id → 核心评分点白名单
     */
    public List<AggregatedQuestion> aggregate(List<InterviewPlanItemRecord> planItems,
                                              List<InterviewTurnRecord> turns,
                                              List<TurnEvaluationRecord> evaluations,
                                              Map<Long, List<String>> corePointsByPlanId) {
        List<ReportSourceView.QuestionView> questions =
                ReportSourceView.buildQuestions(planItems, turns, corePointsByPlanId);
        Map<Integer, String> candidateTurns = ReportGenerator.candidateAnswers(turns);

        Map<Long, List<TurnEvaluationRecord>> evalsByPlan = new LinkedHashMap<>();
        if (evaluations != null) {
            for (TurnEvaluationRecord evaluation : evaluations) {
                if (evaluation.planItemId() != null) {
                    evalsByPlan.computeIfAbsent(evaluation.planItemId(), key -> new ArrayList<>())
                            .add(evaluation);
                }
            }
        }
        Map<Integer, Long> planIdBySeq = new LinkedHashMap<>();
        if (planItems != null) {
            for (InterviewPlanItemRecord item : planItems) {
                planIdBySeq.put(item.seq(), item.id());
            }
        }

        List<AggregatedQuestion> result = new ArrayList<>();
        for (ReportSourceView.QuestionView question : questions) {
            List<TurnEvaluationRecord> itemEvals =
                    evalsByPlan.getOrDefault(planIdBySeq.get(question.seq()), List.of());
            List<String> corePoints = question.corePoints();

            Set<String> hit = new LinkedHashSet<>();
            boolean dontKnow = false;
            boolean offTopic = false;
            List<Integer> scores = new ArrayList<>();
            List<ReportEvidence> evidence = new ArrayList<>();
            Set<String> evidenceKeys = new LinkedHashSet<>();
            for (TurnEvaluationRecord evaluation : itemEvals) {
                for (String point : readStringArray(evaluation.hitPointsJson())) {
                    String trimmed = point == null ? "" : point.trim();
                    if (corePoints.contains(trimmed)) {
                        hit.add(trimmed);
                    }
                }
                JsonNode signals = readTree(evaluation.signalsJson());
                if (signals != null) {
                    dontKnow |= signals.path("dontKnow").asBoolean(false);
                    offTopic |= signals.path("offTopic").asBoolean(false);
                }
                if (evaluation.score() != null) {
                    scores.add(evaluation.score());
                }
                for (TurnEvaluationDraft.Evidence item : readEvidence(evaluation.evidenceJson())) {
                    if (item == null || item.turnSeq() == null || item.quote() == null) {
                        continue;
                    }
                    String content = candidateTurns.get(item.turnSeq());
                    if (!ReportEvidenceValidator.containsQuote(content, item.quote())) {
                        continue;
                    }
                    String key = item.turnSeq() + ":" + item.quote().replaceAll("\\s+", "");
                    if (evidenceKeys.add(key)) {
                        evidence.add(new ReportEvidence(item.turnSeq(), item.quote().trim()));
                    }
                }
            }

            List<String> missed = new ArrayList<>();
            for (String point : corePoints) {
                if (!hit.contains(point)) {
                    missed.add(point);
                }
            }
            Integer score = averageScore(scores);
            result.add(new AggregatedQuestion(
                    question.seq(),
                    question.module(),
                    question.knowledgePoint(),
                    question.questionIntent(),
                    question.questionText(),
                    corePoints,
                    new ArrayList<>(hit),
                    missed,
                    score,
                    dontKnow,
                    offTopic,
                    question.answered(),
                    evidence));
        }
        return result;
    }

    /** 各轮评估分平均四舍五入取整，clamp 1~5；无评估为 null。 */
    private Integer averageScore(List<Integer> scores) {
        if (scores.isEmpty()) {
            return null;
        }
        int sum = 0;
        for (Integer score : scores) {
            sum += score;
        }
        int rounded = (int) Math.round(sum / (double) scores.size());
        return Math.max(1, Math.min(5, rounded));
    }

    private List<String> readStringArray(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
            return list == null ? List.of() : list;
        } catch (RuntimeException e) {
            log.debug("解析 hit/missed JSON 失败: {}", e.getMessage());
            return List.of();
        }
    }

    private List<TurnEvaluationDraft.Evidence> readEvidence(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<TurnEvaluationDraft.Evidence> list =
                    objectMapper.readValue(json, new TypeReference<List<TurnEvaluationDraft.Evidence>>() {
                    });
            return list == null ? List.of() : list;
        } catch (RuntimeException e) {
            log.debug("解析 evidence JSON 失败: {}", e.getMessage());
            return List.of();
        }
    }

    private JsonNode readTree(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (RuntimeException e) {
            log.debug("解析 signals JSON 失败: {}", e.getMessage());
            return null;
        }
    }
}