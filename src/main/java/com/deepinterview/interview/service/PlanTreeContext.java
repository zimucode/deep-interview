package com.deepinterview.interview.service;

import java.util.List;
import java.util.Map;

/**
 * 计划生成的知识树上下文（interview.plan.v2）。
 *
 * <p>candidatePool 是服务端从树里筛出的候选知识点精简视图（约基础题量 3 倍），
 * 模型只能在池内选题；nodeIdByCode 是池内编码 → 节点 id 的白名单，
 * 校验层据此把 knowledgePointCode 转成 knowledge_node_id。
 */
public record PlanTreeContext(
        Long treeId,
        List<String> moduleCodes,
        Map<String, Long> nodeIdByCode,
        Map<String, String> moduleByCode,
        List<Map<String, Object>> candidatePool) {
}
