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
        Conduct conduct) {

    public TurnEvaluationDraft {
        evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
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
