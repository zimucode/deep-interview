package com.deepinterview.interview.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * 计划生成模型的 JSON 输出。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InterviewPlanDraft(List<PlanItemDraft> items) {

    public InterviewPlanDraft {
        items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }
}
