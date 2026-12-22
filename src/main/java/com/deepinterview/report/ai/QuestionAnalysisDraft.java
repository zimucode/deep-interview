package com.deepinterview.report.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * 逐题分析模型的结构化输出。
 *
 * <p>证据引用必须逐字来自候选人在该题下的回答，校验由服务端完成。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionAnalysisDraft(
        String answerSummary,
        List<String> strengths,
        List<String> gaps,
        List<String> logicIssues,
        String improvement,
        List<EvidenceDraft> evidence) {

    public QuestionAnalysisDraft {
        strengths = strengths == null ? new ArrayList<>() : new ArrayList<>(strengths);
        gaps = gaps == null ? new ArrayList<>() : new ArrayList<>(gaps);
        logicIssues = logicIssues == null ? new ArrayList<>() : new ArrayList<>(logicIssues);
        evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
    }

    /**
     * 模型给出的证据草稿（未校验）。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EvidenceDraft(Integer turnSeq, String quote) {
    }
}
