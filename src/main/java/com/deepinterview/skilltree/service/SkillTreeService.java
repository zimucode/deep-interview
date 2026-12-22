package com.deepinterview.skilltree.service;

import com.deepinterview.skilltree.domain.KnowledgeNodeRecord;
import com.deepinterview.skilltree.domain.SkillTreeRecord;
import com.deepinterview.skilltree.mapper.KnowledgeNodeMapper;
import com.deepinterview.skilltree.mapper.SkillTreeMapper;
import com.deepinterview.skilltree.web.SkillTreeDtos;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 知识树只读服务（第一版）。
 *
 * <p>可见范围：内置树（user_id 为空）+ 本人的树；其他用户的树一律按不存在处理。
 * AI 生成、编辑、确认等写能力在后续版本补充。
 */
@Service
public class SkillTreeService {

    private final SkillTreeMapper skillTreeMapper;
    private final KnowledgeNodeMapper knowledgeNodeMapper;
    private final ObjectMapper objectMapper;

    public SkillTreeService(SkillTreeMapper skillTreeMapper,
                            KnowledgeNodeMapper knowledgeNodeMapper,
                            ObjectMapper objectMapper) {
        this.skillTreeMapper = skillTreeMapper;
        this.knowledgeNodeMapper = knowledgeNodeMapper;
        this.objectMapper = objectMapper;
    }

    public List<SkillTreeDtos.TreeSummaryView> list(Long userId) {
        List<SkillTreeDtos.TreeSummaryView> result = new ArrayList<>();
        for (SkillTreeRecord tree : skillTreeMapper.findVisibleByUserId(userId)) {
            result.add(new SkillTreeDtos.TreeSummaryView(
                    tree.id(), tree.name(), tree.direction(), tree.level(),
                    tree.source(), tree.status(),
                    knowledgeNodeMapper.countByType(tree.id(), "CATEGORY"),
                    knowledgeNodeMapper.countByType(tree.id(), "LEAF")));
        }
        return result;
    }

    public SkillTreeDtos.TreeDetailView detail(Long userId, Long treeId) {
        SkillTreeRecord tree = findVisible(userId, treeId);
        List<KnowledgeNodeRecord> nodes = knowledgeNodeMapper.findByTreeId(treeId);

        // 先按父节点分组叶子，再按模块顺序组装，保持 sort_order。
        Map<Long, List<SkillTreeDtos.NodeView>> childrenByParent = new LinkedHashMap<>();
        for (KnowledgeNodeRecord node : nodes) {
            if ("LEAF".equals(node.nodeType()) && node.parentId() != null) {
                childrenByParent.computeIfAbsent(node.parentId(), key -> new ArrayList<>())
                        .add(toNodeView(node));
            }
        }
        List<SkillTreeDtos.ModuleView> modules = new ArrayList<>();
        for (KnowledgeNodeRecord node : nodes) {
            if ("CATEGORY".equals(node.nodeType())) {
                modules.add(new SkillTreeDtos.ModuleView(
                        node.id(), node.code(), node.name(),
                        childrenByParent.getOrDefault(node.id(), List.of())));
            }
        }
        return new SkillTreeDtos.TreeDetailView(
                tree.id(), tree.name(), tree.direction(), tree.level(),
                tree.source(), tree.status(), readSchema(tree.schemaJson()), modules);
    }

    /**
     * 读取本人可见的树（内置或本人所有），不可见按不存在处理；供面试选树校验复用。
     */
    public SkillTreeRecord findVisible(Long userId, Long treeId) {
        SkillTreeRecord tree = skillTreeMapper.findById(treeId);
        if (tree == null || (tree.userId() != null && !tree.userId().equals(userId))) {
            throw new SkillTreeNotFoundException("知识树不存在或无权访问");
        }
        return tree;
    }

    private SkillTreeDtos.NodeView toNodeView(KnowledgeNodeRecord node) {
        return new SkillTreeDtos.NodeView(
                node.id(), node.code(), node.name(),
                readAliases(node.aliasesJson()), readAttrs(node.attrsJson()));
    }

    private JsonNode readSchema(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return objectMapper.createObjectNode();
        }
    }

    private List<String> readAliases(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private Map<String, Object> readAttrs(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }
}
