package com.deepinterview.interview.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * 计划项的评分要点；仅用于约束评估模型，不作为 Java 的硬阈值公式。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PlanRubric(List<String> corePoints, List<String> extraPoints) {

    public PlanRubric {
        corePoints = corePoints == null ? new ArrayList<>() : new ArrayList<>(corePoints);
        extraPoints = extraPoints == null ? new ArrayList<>() : new ArrayList<>(extraPoints);
    }
}
