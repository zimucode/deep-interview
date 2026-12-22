package com.deepinterview.report.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * 批量表达（report.question-batch.v1）的模型输出：整场逐题文字表达一次产出。
 *
 * <p>只负责文字表达；证据与命中事实由服务端聚合提供，不信任模型输出。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionBatchDraft(List<QuestionItemDraft> items) {

    public QuestionBatchDraft {
        items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QuestionItemDraft(
            Integer planItemSeq,
            String answerSummary,
            List<String> strengths,
            List<String> gaps,
            List<String> logicIssues,
            String improvement) {

        public QuestionItemDraft {
            strengths = strengths == null ? new ArrayList<>() : new ArrayList<>(strengths);
            gaps = gaps == null ? new ArrayList<>() : new ArrayList<>(gaps);
            logicIssues = logicIssues == null ? new ArrayList<>() : new ArrayList<>(logicIssues);
        }
    }
}