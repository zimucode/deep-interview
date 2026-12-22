package com.deepinterview.report.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 报告聚合路径的单题事实（纯 Java 聚合面试评估产出，不含模型表达）。
 *
 * @param planItemSeq   计划项序号
 * @param module        模块编码
 * @param knowledgePoint 知识点名称
 * @param questionIntent 考察目标
 * @param questionText  面试官实际问出的题目（可能为空）
 * @param corePoints    核心评分点白名单
 * @param hitPoints     各轮评估命中合并去重（仅限 corePoints 内）
 * @param missedPoints  corePoints 中未命中的点
 * @param score         各轮评估分平均取整 1~5；无评估为 null
 * @param dontKnow      任一轮评估信号为「不会」
 * @param offTopic      任一轮评估信号为「跑题」
 * @param answered      是否有候选人回答
 * @param evidence      校验通过的证据（轮次序号 + 原话片段）
 */
public record AggregatedQuestion(
        int planItemSeq,
        String module,
        String knowledgePoint,
        String questionIntent,
        String questionText,
        List<String> corePoints,
        List<String> hitPoints,
        List<String> missedPoints,
        Integer score,
        boolean dontKnow,
        boolean offTopic,
        boolean answered,
        List<ReportEvidence> evidence) {

    public AggregatedQuestion {
        corePoints = corePoints == null ? new ArrayList<>() : new ArrayList<>(corePoints);
        hitPoints = hitPoints == null ? new ArrayList<>() : new ArrayList<>(hitPoints);
        missedPoints = missedPoints == null ? new ArrayList<>() : new ArrayList<>(missedPoints);
        evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
    }
}