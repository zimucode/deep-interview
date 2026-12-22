package com.deepinterview.interview.ai;

import com.deepinterview.interview.domain.PlanRubric;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * 一个主问题草稿。
 *
 * <p>sourceType=RESUME_PROJECT 时 sourceRef 为简历锚点；sourceType=SCENARIO 且
 * module=CONCURRENCY 时为并发题。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PlanItemDraft(
        String module,
        String knowledgePoint,
        String knowledgePointCode,
        String questionIntent,
        Integer difficulty,
        Boolean allowFollowUp,
        Integer maxFollowUp,
        List<String> followUpPool,
        Integer estimateMinutes,
        String sourceType,
        String sourceRef,
        PlanRubric rubric) {

    public PlanItemDraft {
        followUpPool = followUpPool == null ? new ArrayList<>() : new ArrayList<>(followUpPool);
    }
}
