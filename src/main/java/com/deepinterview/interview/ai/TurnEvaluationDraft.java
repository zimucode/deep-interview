package com.deepinterview.interview.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * 逐轮评估模型的结构化输出。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TurnEvaluationDraft(
        Integer score,
        String suggestedAction,
        String suggestedDirection,
        Signals signals,
        List<Evidence> evidence,
        Conduct conduct,
        List<RubricHit> rubricHits) {

    public TurnEvaluationDraft {
        evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
        rubricHits = rubricHits == null ? new ArrayList<>() : new ArrayList<>(rubricHits);
    }

    /**
     * 逐评分点命中（interview.eval.v2）。point 逐字来自 rubric.corePoints；
     * hit=true 时 quote 必须是本轮回答原话子串，服务端二次校验。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RubricHit(String point, Boolean hit, String quote) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Signals(Boolean dontKnow, Boolean offTopic) {
        public boolean meansDontKnow() {
            return Boolean.TRUE.equals(dontKnow);
        }

        public boolean meansOffTopic() {
            return Boolean.TRUE.equals(offTopic);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Evidence(Integer turnSeq, String quote) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Conduct(
            String severity,
            String reason,
            Integer evidenceTurnSeq,
            String quote) {

        public boolean severe() {
            return "SEVERE".equalsIgnoreCase(severity);
        }
    }
}
