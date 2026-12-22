package com.deepinterview.report.service;

import com.deepinterview.interview.mapper.InterviewPlanItemRecord;
import com.deepinterview.interview.mapper.InterviewTurnRecord;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报告生成时的输入视图：把归档的面试数据整理成「按题分组」的结构。
 *
 * <p>只读归档数据，不改动面试内容。
 */
public final class ReportSourceView {

    /**
     * 单题上下文。
     *
     * @param seq             计划项序号
     * @param module          模块
     * @param knowledgePoint  知识点
     * @param questionIntent  考察目标
     * @param questionText    面试官实际问出的题目（可能为空）
     * @param corePoints      核心评分点
     * @param answers         候选人在该题下的回答（轮次序号 → 原文）
     */
    public record QuestionView(
            int seq,
            String module,
            String knowledgePoint,
            String questionIntent,
            String questionText,
            List<String> corePoints,
            Map<Integer, String> answers) {

        public QuestionView {
            corePoints = corePoints == null ? new ArrayList<>() : new ArrayList<>(corePoints);
            answers = answers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(answers);
        }

        public boolean answered() {
            return !answers.isEmpty();
        }
    }

    private ReportSourceView() {
    }

    /**
     * 按计划项顺序整理出逐题上下文。
     *
     * @param planItems        归档的计划项
     * @param turns            归档的轮次
     * @param corePointsByPlanId 计划项 id → 核心评分点（由调用方用 ObjectMapper 解析 rubric 得到）
     */
    public static List<QuestionView> buildQuestions(List<InterviewPlanItemRecord> planItems,
                                                    List<InterviewTurnRecord> turns,
                                                    Map<Long, List<String>> corePointsByPlanId) {
        Map<Long, String> questionTextByPlanId = new LinkedHashMap<>();
        Map<Long, Map<Integer, String>> answersByPlanId = new LinkedHashMap<>();
        if (turns != null) {
            for (InterviewTurnRecord turn : turns) {
                if (turn.planItemId() == null) {
                    continue;
                }
                if ("INTERVIEWER".equals(turn.role()) && "QUESTION".equals(turn.turnType())) {
                    questionTextByPlanId.putIfAbsent(turn.planItemId(),
                            turn.content() == null ? "" : turn.content());
                }
                if ("CANDIDATE".equals(turn.role()) && "ANSWER".equals(turn.turnType())) {
                    answersByPlanId
                            .computeIfAbsent(turn.planItemId(), key -> new LinkedHashMap<>())
                            .put(turn.seq(), turn.content() == null ? "" : turn.content());
                }
            }
        }

        List<QuestionView> result = new ArrayList<>();
        if (planItems == null) {
            return result;
        }
        for (InterviewPlanItemRecord item : planItems) {
            Map<Integer, String> answers = answersByPlanId.getOrDefault(item.id(), new LinkedHashMap<>());
            List<String> corePoints = corePointsByPlanId == null
                    ? List.of()
                    : corePointsByPlanId.getOrDefault(item.id(), List.of());
            result.add(new QuestionView(
                    item.seq(),
                    item.module(),
                    item.knowledgePoint(),
                    item.goal(),
                    questionTextByPlanId.get(item.id()),
                    corePoints,
                    answers));
        }
        return result;
    }
}
