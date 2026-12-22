package com.deepinterview.report.service;

import com.deepinterview.ai.AiResponse;
import com.deepinterview.interview.mapper.InterviewPlanItemRecord;
import com.deepinterview.interview.mapper.InterviewSessionRecord;
import com.deepinterview.interview.mapper.InterviewTurnRecord;
import com.deepinterview.interview.mapper.TurnEvaluationRecord;
import com.deepinterview.report.ai.QuestionAnalysisDraft;
import com.deepinterview.report.ai.QuestionBatchDraft;
import com.deepinterview.report.ai.ReportJson;
import com.deepinterview.report.ai.ReportPrompts;
import com.deepinterview.report.ai.ReportSummaryDraft;
import com.deepinterview.report.domain.AggregatedQuestion;
import com.deepinterview.report.domain.Improvement;
import com.deepinterview.report.domain.PerQuestionAnalysis;
import com.deepinterview.report.domain.ReportContent;
import com.deepinterview.report.domain.ReportEvidence;
import com.deepinterview.report.domain.SoftSkillObservation;
import com.deepinterview.report.domain.TechnicalDimension;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * 报告内容生成：逐题分析 → 汇总 → 服务端校验 → 落库。
 *
 * <p>模型只负责分析与表达；能不能写成正式结论由服务端规则决定。
 */
@Service
public class ReportGenerator {

    private static final Logger log = LoggerFactory.getLogger(ReportGenerator.class);

    /** 汇总输出上限：逐题结果拼接后内容较多，给比默认 4096 更宽的输出预算。 */
    private static final int SUMMARY_MAX_TOKENS = 8192;

    /** 批量表达输出上限：整场逐题一次产出。 */
    private static final int BATCH_MAX_TOKENS = 8192;

    private final ReportAgentService agentService;
    private final ObjectMapper objectMapper;

    public ReportGenerator(ReportAgentService agentService, ObjectMapper objectMapper) {
        this.agentService = agentService;
        this.objectMapper = objectMapper;
    }

    /**
     * 生成单题分析。
     *
     * @param question 题上下文
     * @return 通过证据校验的逐题分析；模型输出不可用时返回 null（由调用方记录失败）
     */
    public PerQuestionAnalysis analyzeQuestion(Long userId, Long sessionId,
                                               ReportSourceView.QuestionView question) {
        Map<Integer, String> answers = question.answers();
        if (answers.isEmpty()) {
            return null;
        }
        String questionJson = writeJson(Map.of(
                "seq", question.seq(),
                "module", question.module() == null ? "" : question.module(),
                "knowledgePoint", question.knowledgePoint() == null ? "" : question.knowledgePoint(),
                "questionIntent", question.questionIntent() == null ? "" : question.questionIntent(),
                "question", question.questionText() == null ? "" : question.questionText(),
                "corePoints", question.corePoints()));
        List<Map<String, Object>> answerViews = new ArrayList<>();
        for (Map.Entry<Integer, String> entry : answers.entrySet()) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("turnSeq", entry.getKey());
            view.put("content", entry.getValue());
            answerViews.add(view);
        }
        String answersJson = writeJson(answerViews);

        AiResponse response = agentService.complete(userId, sessionId, ReportPrompts.QUESTION_VERSION,
                ReportPrompts.questionSystem(), ReportPrompts.questionUser(questionJson, answersJson));
        String json = ReportJson.extractJson(response.content());
        if (json == null) {
            throw new IllegalStateException("逐题分析输出不是 JSON");
        }
        QuestionAnalysisDraft draft = parseDraft(json, QuestionAnalysisDraft.class, "逐题分析");
        List<ReportEvidence> evidence = ReportEvidenceValidator.filterValid(
                draft.evidence(), answers, answers.keySet());
        return new PerQuestionAnalysis(
                question.seq(),
                question.questionText() == null ? question.knowledgePoint() : question.questionText(),
                draft.answerSummary(),
                capList(draft.strengths(), 2),
                capList(draft.gaps(), 2),
                capList(draft.logicIssues(), 1),
                draft.improvement(),
                capList(evidence, 2),
                true);
    }

    /**
     * 批量表达：整场逐题事实一次交给模型写文字，证据与命中事实仍取服务端聚合。
     *
     * <p>模型漏题时用 missedPoints 回填 gaps，不整体失败；计划外 seq 丢弃。
     *
     * @param questions 已过滤为已作答的聚合事实
     * @return 与逐题路径同结构的分析列表，顺序与输入一致
     */
    public List<PerQuestionAnalysis> analyzeQuestionsBatch(Long userId, Long sessionId,
                                                           List<AggregatedQuestion> questions) {
        List<Map<String, Object>> batchViews = new ArrayList<>();
        for (AggregatedQuestion question : questions) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("seq", question.planItemSeq());
            view.put("module", question.module() == null ? "" : question.module());
            view.put("knowledgePoint", question.knowledgePoint() == null ? "" : question.knowledgePoint());
            view.put("questionIntent", question.questionIntent() == null ? "" : question.questionIntent());
            view.put("corePoints", question.corePoints());
            view.put("hitPoints", question.hitPoints());
            view.put("missedPoints", question.missedPoints());
            view.put("score", question.score());
            view.put("dontKnow", question.dontKnow());
            view.put("offTopic", question.offTopic());
            view.put("evidence", question.evidence().stream().limit(2)
                    .map(item -> Map.of("turnSeq", item.turnSeq(), "quote", item.quote()))
                    .toList());
            batchViews.add(view);
        }
        String batchJson = writeJson(batchViews);

        AiResponse response = agentService.complete(userId, sessionId, ReportPrompts.QUESTION_BATCH_VERSION,
                ReportPrompts.questionBatchSystem(), ReportPrompts.questionBatchUser(batchJson),
                BATCH_MAX_TOKENS);
        String json = ReportJson.extractJson(response.content());
        if (json == null) {
            throw new IllegalStateException("批量表达输出不是 JSON");
        }
        QuestionBatchDraft draft = parseDraft(json, QuestionBatchDraft.class, "批量表达");

        Map<Integer, QuestionBatchDraft.QuestionItemDraft> draftBySeq = new LinkedHashMap<>();
        for (QuestionBatchDraft.QuestionItemDraft item : draft.items()) {
            if (item != null && item.planItemSeq() != null) {
                draftBySeq.putIfAbsent(item.planItemSeq(), item);
            }
        }

        List<PerQuestionAnalysis> result = new ArrayList<>();
        for (AggregatedQuestion question : questions) {
            String questionText = question.questionText() == null || question.questionText().isBlank()
                    ? question.knowledgePoint() : question.questionText();
            List<ReportEvidence> evidence = capList(question.evidence(), 2);
            QuestionBatchDraft.QuestionItemDraft item = draftBySeq.get(question.planItemSeq());
            if (item == null) {
                // 模型漏题：用聚合事实回填，不整体失败。
                result.add(new PerQuestionAnalysis(question.planItemSeq(), questionText,
                        "", List.of(), capList(question.missedPoints(), 2), List.of(), "",
                        evidence, true));
                continue;
            }
            result.add(new PerQuestionAnalysis(
                    question.planItemSeq(),
                    questionText,
                    item.answerSummary(),
                    capList(item.strengths(), 2),
                    capList(item.gaps(), 2),
                    capList(item.logicIssues(), 1),
                    item.improvement(),
                    evidence,
                    true));
        }
        return result;
    }

    /**
     * 汇总整场报告：只使用已通过校验的逐题分析结果。
     *
     * @param session  会话基本信息
     * @param analyses 已完成的逐题分析
     * @param candidateTurns 全场候选人回答（轮次序号 → 原文），用于校验汇总证据
     * @param completenessNote 完整性说明（服务端生成）
     */
    public ReportContent summarize(Long userId, Long sessionId, InterviewSessionRecord session,
                                   List<PerQuestionAnalysis> analyses,
                                   Map<Integer, String> candidateTurns,
                                   String completenessNote) {
        String modelName = agentService.modelName(userId);
        List<Map<String, Object>> perQuestionViews = new ArrayList<>();
        for (PerQuestionAnalysis analysis : analyses) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("seq", analysis.planItemSeq());
            view.put("question", analysis.question());
            view.put("answerSummary", analysis.answerSummary());
            view.put("strengths", analysis.strengths());
            view.put("gaps", analysis.gaps());
            view.put("logicIssues", analysis.logicIssues());
            view.put("improvement", analysis.improvement());
            view.put("evidence", analysis.evidence().stream()
                    .map(item -> Map.of("turnSeq", item.turnSeq(), "quote", item.quote()))
                    .toList());
            perQuestionViews.add(view);
        }
        Map<String, Object> sessionView = new LinkedHashMap<>();
        sessionView.put("direction", session.direction());
        sessionView.put("difficulty", session.difficulty());
        sessionView.put("endReason", session.endReason());
        sessionView.put("elapsedSeconds", session.elapsedSeconds());
        sessionView.put("mainAsked", session.mainAsked());
        sessionView.put("questionCount", analyses.size());

        String perQuestionJson = writeJson(perQuestionViews);
        String sessionJson = writeJson(sessionView);

        AiResponse response = agentService.complete(userId, sessionId, ReportPrompts.SUMMARY_VERSION,
                ReportPrompts.summarySystem(), ReportPrompts.summaryUser(perQuestionJson, sessionJson),
                SUMMARY_MAX_TOKENS);
        String json = ReportJson.extractJson(response.content());
        if (json == null) {
            throw new IllegalStateException("报告汇总输出不是 JSON");
        }
        ReportSummaryDraft draft = parseDraft(json, ReportSummaryDraft.class, "报告汇总");
        if (ReportContentRules.containsHiringVerdict(List.of(
                nullToEmpty(draft.summary()),
                collectTechnicalText(draft),
                collectSoftSkillText(draft),
                collectImprovementText(draft)))) {
            throw new IllegalStateException("报告输出包含招聘判断类表述");
        }

        List<TechnicalDimension> technical = new ArrayList<>();
        if (draft.technical() != null) {
            for (ReportSummaryDraft.TechnicalDraft item : draft.technical()) {
                if (item == null || !ReportContentRules.isTechnicalDimension(item.dimension())) {
                    continue;
                }
                List<ReportEvidence> evidence = capList(ReportEvidenceValidator.filterValid(
                        item.evidence(), candidateTurns, null), 2);
                Integer score = ReportContentRules.isValidScore(item.score()) ? item.score() : null;
                String description = item.description();
                if (evidence.isEmpty()) {
                    // 没有可核验证据就不给分，改成「暂无法判断」。
                    score = null;
                    description = "暂无法判断：本次回答没有可用于支撑该维度的原文证据。";
                }
                technical.add(new TechnicalDimension(item.dimension().trim(), score,
                        description == null ? "" : description.trim(), evidence));
            }
        }

        List<SoftSkillObservation> softSkills = new ArrayList<>();
        if (draft.softSkills() != null) {
            for (ReportSummaryDraft.SoftSkillDraft item : draft.softSkills()) {
                if (item == null || !ReportContentRules.isSoftSkillDimension(item.dimension())) {
                    continue;
                }
                List<ReportEvidence> evidence = capList(ReportEvidenceValidator.filterValid(
                        item.evidence(), candidateTurns, null), 2);
                String observation = item.observation();
                if (ReportEvidenceValidator.distinctTurnCount(evidence) < 2) {
                    evidence = List.of();
                    observation = "证据不足，暂无法判断：需要至少两条来自不同轮次的实际回答。";
                }
                softSkills.add(new SoftSkillObservation(item.dimension().trim(),
                        observation == null ? "" : observation.trim(), evidence));
            }
        }

        List<Improvement> improvements = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (draft.improvements() != null) {
            for (ReportSummaryDraft.ImprovementDraft item : draft.improvements()) {
                if (item == null || item.title() == null || item.title().isBlank()) {
                    continue;
                }
                String title = item.title().trim();
                if (!seen.add(title)) {
                    continue;
                }
                improvements.add(new Improvement(title,
                        item.suggestion() == null ? "" : item.suggestion().trim()));
                if (improvements.size() >= 3) {
                    break;
                }
            }
        }

        return new ReportContent(
                nullToEmpty(draft.summary()).trim(),
                technical,
                softSkills,
                analyses,
                improvements,
                completenessNote,
                modelName,
                ReportPrompts.SUMMARY_VERSION);
    }

    /**
     * 解析模型草稿：输出被 max_tokens 截断时，丢掉写了一半的末尾元素、补齐括号后再解析，
     * 保留已写完的部分（缺失证据的维度会被后续校验降级为「暂无法判断」）。
     */
    private <T> T parseDraft(String json, Class<T> type, String label) {
        RuntimeException first;
        try {
            T draft = objectMapper.readValue(json, type);
            if (draft != null) {
                return draft;
            }
            throw new IllegalStateException(label + "内容为空");
        } catch (IllegalStateException e) {
            throw e;
        } catch (RuntimeException e) {
            first = e;
        }
        String repaired = ReportJson.repairTruncatedJson(json);
        if (repaired != null) {
            try {
                T draft = objectMapper.readValue(repaired, type);
                if (draft != null) {
                    log.warn("{}输出被截断，已修复并保留完整部分", label);
                    return draft;
                }
            } catch (RuntimeException e) {
                log.debug("{}修复后仍解析失败: {}", label, e.getMessage());
            }
        }
        throw first;
    }

    private String collectTechnicalText(ReportSummaryDraft draft) {
        List<String> texts = new ArrayList<>();
        if (draft.technical() != null) {
            for (ReportSummaryDraft.TechnicalDraft item : draft.technical()) {
                if (item != null) {
                    texts.add(nullToEmpty(item.description()));
                }
            }
        }
        return String.join("\n", texts);
    }

    private String collectSoftSkillText(ReportSummaryDraft draft) {
        List<String> texts = new ArrayList<>();
        if (draft.softSkills() != null) {
            for (ReportSummaryDraft.SoftSkillDraft item : draft.softSkills()) {
                if (item != null) {
                    texts.add(nullToEmpty(item.observation()));
                }
            }
        }
        return String.join("\n", texts);
    }

    private String collectImprovementText(ReportSummaryDraft draft) {
        List<String> texts = new ArrayList<>();
        if (draft.improvements() != null) {
            for (ReportSummaryDraft.ImprovementDraft item : draft.improvements()) {
                if (item != null) {
                    texts.add(nullToEmpty(item.title()));
                    texts.add(nullToEmpty(item.suggestion()));
                }
            }
        }
        return String.join("\n", texts);
    }

    private static <T> List<T> capList(List<T> list, int max) {
        if (list == null) {
            return List.of();
        }
        return list.size() <= max ? list : list.subList(0, max);
    }

    private String nullToEmpty(String text) {
        return text == null ? "" : text;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException e) {
            log.warn("报告 JSON 序列化失败: {}", e.getMessage());
            throw new IllegalStateException("报告 JSON 序列化失败", e);
        }
    }

    /**
     * 保留给需要读取归档评估的调用方。
     */
    public static Map<Integer, String> candidateAnswers(List<InterviewTurnRecord> turns) {
        Map<Integer, String> result = new LinkedHashMap<>();
        if (turns == null) {
            return result;
        }
        for (InterviewTurnRecord turn : turns) {
            if ("CANDIDATE".equals(turn.role()) && "ANSWER".equals(turn.turnType())) {
                result.put(turn.seq(), turn.content() == null ? "" : turn.content());
            }
        }
        return result;
    }

    /**
     * 保留给需要读取归档评估的调用方。
     */
    public static Map<Long, List<String>> corePointsOf(List<InterviewPlanItemRecord> items,
                                                       ObjectMapper objectMapper) {
        Map<Long, List<String>> result = new LinkedHashMap<>();
        if (items == null) {
            return result;
        }
        for (InterviewPlanItemRecord item : items) {
            List<String> points = new ArrayList<>();
            String rubricJson = item.rubricJson();
            if (rubricJson != null && !rubricJson.isBlank()) {
                try {
                    com.deepinterview.interview.domain.PlanRubric rubric =
                            objectMapper.readValue(rubricJson, com.deepinterview.interview.domain.PlanRubric.class);
                    if (rubric != null && rubric.corePoints() != null) {
                        for (String point : rubric.corePoints()) {
                            if (point != null && !point.isBlank()) {
                                points.add(point.trim());
                            }
                        }
                    }
                } catch (RuntimeException e) {
                    log.debug("解析 rubric 失败 planItemId={}: {}", item.id(), e.getMessage());
                }
            }
            result.put(item.id(), points);
        }
        return result;
    }

}
