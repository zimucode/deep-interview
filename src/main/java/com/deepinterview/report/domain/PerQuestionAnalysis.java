package com.deepinterview.report.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 单题分析结论。
 *
 * @param planItemSeq   计划项序号（对应 interview_plan_item.seq）
 * @param question      题目（取自面试官提问）
 * @param answerSummary 回答摘要
 * @param strengths     做得好的地方
 * @param gaps          遗漏或错误
 * @param logicIssues   逻辑或证据问题
 * @param improvement   本题改进建议
 * @param evidence      支撑该结论的证据
 * @param answered      该题是否真的作答（未作答 / 被跳过时为 false）
 */
public record PerQuestionAnalysis(
        int planItemSeq,
        String question,
        String answerSummary,
        List<String> strengths,
        List<String> gaps,
        List<String> logicIssues,
        String improvement,
        List<ReportEvidence> evidence,
        boolean answered) {

    public PerQuestionAnalysis {
        strengths = strengths == null ? new ArrayList<>() : new ArrayList<>(strengths);
        gaps = gaps == null ? new ArrayList<>() : new ArrayList<>(gaps);
        logicIssues = logicIssues == null ? new ArrayList<>() : new ArrayList<>(logicIssues);
        evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
    }
}
