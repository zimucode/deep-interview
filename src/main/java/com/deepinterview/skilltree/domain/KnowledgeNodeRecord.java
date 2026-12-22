package com.deepinterview.skilltree.domain;

import java.time.LocalDateTime;

/**
 * knowledge_node 表记录。aliasesJson / attrsJson 为 JSON 文本，服务层解析。
 */
public record KnowledgeNodeRecord(
        Long id,
        Long treeId,
        Long parentId,
        String code,
        String name,
        String aliasesJson,
        String nodeType,
        String attrsJson,
        int sortOrder,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
