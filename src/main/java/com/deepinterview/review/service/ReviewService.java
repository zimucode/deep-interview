package com.deepinterview.review.service;

import com.deepinterview.review.domain.KnowledgeAssessmentView;
import com.deepinterview.review.mapper.KnowledgeAssessmentMapper;
import com.deepinterview.review.mapper.UserKnowledgeMasteryMapper;
import com.deepinterview.review.mapper.UserKnowledgeMasteryRecord;
import com.deepinterview.review.web.ReviewDtos;
import com.deepinterview.skilltree.domain.KnowledgeNodeRecord;
import com.deepinterview.skilltree.domain.SkillTreeRecord;
import com.deepinterview.skilltree.mapper.KnowledgeNodeMapper;
import com.deepinterview.skilltree.mapper.SkillTreeMapper;
import com.deepinterview.skilltree.service.SkillTreeNotFoundException;
import com.deepinterview.skilltree.service.SkillTreeService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 知识复习：覆盖度 + 风险主视图。未考察不等于 0 分，只表示还没有证据。
 */
@Service
public class ReviewService {

    private final SkillTreeMapper skillTreeMapper;
    private final SkillTreeService skillTreeService;
    private final KnowledgeNodeMapper knowledgeNodeMapper;
    private final UserKnowledgeMasteryMapper masteryMapper;
    private final KnowledgeAssessmentMapper assessmentMapper;
    private final ObjectMapper objectMapper;

    public ReviewService(SkillTreeMapper skillTreeMapper, SkillTreeService skillTreeService,
                         KnowledgeNodeMapper knowledgeNodeMapper,
                         UserKnowledgeMasteryMapper masteryMapper,
                         KnowledgeAssessmentMapper assessmentMapper,
                         ObjectMapper objectMapper) {
        this.skillTreeMapper = skillTreeMapper;
        this.skillTreeService = skillTreeService;
        this.knowledgeNodeMapper = knowledgeNodeMapper;
        this.masteryMapper = masteryMapper;
        this.assessmentMapper = assessmentMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 复习总览：按模块统计覆盖度，风险清单按「未考察 → 薄弱 → 待巩固」排序。
     *
     * @param treeId 可选；不传时取本人可见的第一棵树（内置树优先）
     */
    public ReviewDtos.OverviewResponse overview(Long userId, Long treeId) {
        SkillTreeRecord tree = treeId != null
                ? skillTreeService.findVisible(userId, treeId)
                : firstVisibleTree(userId);
        if (tree == null) {
            return new ReviewDtos.OverviewResponse(null, null, null, List.of(), List.of());
        }
        List<KnowledgeNodeRecord> nodes = knowledgeNodeMapper.findByTreeId(tree.id());
        Map<Long, UserKnowledgeMasteryRecord> masteryByNode = new LinkedHashMap<>();
        for (UserKnowledgeMasteryRecord mastery : masteryMapper.listByUserId(userId)) {
            masteryByNode.put(mastery.knowledgeNodeId(), mastery);
        }
        Map<Long, List<KnowledgeNodeRecord>> leavesByParent = new LinkedHashMap<>();
        for (KnowledgeNodeRecord node : nodes) {
            if ("LEAF".equals(node.nodeType()) && node.parentId() != null) {
                leavesByParent.computeIfAbsent(node.parentId(), key -> new ArrayList<>()).add(node);
            }
        }

        List<ReviewDtos.ModuleOverview> modules = new ArrayList<>();
        List<ReviewDtos.NodeBrief> riskNodes = new ArrayList<>();
        for (KnowledgeNodeRecord category : nodes) {
            if (!"CATEGORY".equals(category.nodeType())) {
                continue;
            }
            List<ReviewDtos.NodeBrief> briefs = new ArrayList<>();
            int assessed = 0;
            int mastered = 0;
            int weak = 0;
            int unassessed = 0;
            for (KnowledgeNodeRecord leaf : leavesByParent.getOrDefault(category.id(), List.of())) {
                ReviewDtos.NodeBrief brief = toBrief(leaf, masteryByNode.get(leaf.id()));
                briefs.add(brief);
                switch (brief.level()) {
                    case MasteryService.UNKNOWN -> unassessed++;
                    case MasteryService.WEAK -> {
                        weak++;
                        assessed++;
                    }
                    case MasteryService.MASTERED -> {
                        mastered++;
                        assessed++;
                    }
                    default -> assessed++;
                }
                if (riskRank(brief.level()) <= 2) {
                    riskNodes.add(brief);
                }
            }
            briefs.sort(Comparator.comparingInt((ReviewDtos.NodeBrief b) -> riskRank(b.level()))
                    .thenComparing(ReviewDtos.NodeBrief::code));
            modules.add(new ReviewDtos.ModuleOverview(category.id(), category.code(), category.name(),
                    briefs.size(), assessed, mastered, weak, unassessed, briefs));
        }
        riskNodes.sort(Comparator.comparingInt((ReviewDtos.NodeBrief b) -> riskRank(b.level()))
                .thenComparing(ReviewDtos.NodeBrief::code));
        return new ReviewDtos.OverviewResponse(tree.id(), tree.name(), tree.direction(), modules, riskNodes);
    }

    /**
     * 节点详情： attrs 动态渲染 + 掌握度 + 证据来源（可跳回报告）。
     */
    public ReviewDtos.NodeDetailResponse nodeDetail(Long userId, Long nodeId) {
        KnowledgeNodeRecord node = knowledgeNodeMapper.findById(nodeId);
        if (node == null) {
            throw new SkillTreeNotFoundException("知识节点不存在");
        }
        skillTreeService.findVisible(userId, node.treeId());
        UserKnowledgeMasteryRecord mastery = masteryMapper.findByUserAndNode(userId, nodeId);
        ReviewDtos.MasteryView masteryView = mastery == null
                ? new ReviewDtos.MasteryView(MasteryService.UNKNOWN, 0, 0, null, null)
                : new ReviewDtos.MasteryView(mastery.level(), mastery.sessionCount(),
                mastery.evidenceCount(), mastery.lastSessionId(), mastery.lastAssessedAt());

        List<ReviewDtos.SourceView> sources = new ArrayList<>();
        for (KnowledgeAssessmentView view : assessmentMapper.findViewsByUserAndNode(userId, nodeId)) {
            sources.add(new ReviewDtos.SourceView(view.sessionId(), view.reportId(), view.planItemSeq(),
                    view.outcome(), view.rubricHitRate(),
                    readList(view.gapsJson()), readList(view.evidenceJson()), view.createdAt()));
        }
        return new ReviewDtos.NodeDetailResponse(node.id(), node.treeId(), node.code(), node.name(),
                node.nodeType(), readAttrs(node.attrsJson()), masteryView, sources);
    }

    private SkillTreeRecord firstVisibleTree(Long userId) {
        List<SkillTreeRecord> trees = skillTreeMapper.findVisibleByUserId(userId);
        return trees.isEmpty() ? null : trees.get(0);
    }

    private ReviewDtos.NodeBrief toBrief(KnowledgeNodeRecord node, UserKnowledgeMasteryRecord mastery) {
        if (mastery == null) {
            return new ReviewDtos.NodeBrief(node.id(), node.code(), node.name(),
                    MasteryService.UNKNOWN, 0, 0, null);
        }
        return new ReviewDtos.NodeBrief(node.id(), node.code(), node.name(), mastery.level(),
                mastery.sessionCount(), mastery.evidenceCount(), mastery.lastSessionId());
    }

    /** 风险排序：未考察 0 → 薄弱 1 → 待巩固 2 → 初步掌握 3 → 已掌握 4。 */
    private int riskRank(String level) {
        return switch (level) {
            case MasteryService.UNKNOWN -> 0;
            case MasteryService.WEAK -> 1;
            case MasteryService.NEEDS_PRACTICE -> 2;
            case MasteryService.PRELIMINARY -> 3;
            default -> 4;
        };
    }

    private Map<String, Object> readAttrs(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    private List<Object> readList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, List.class);
        } catch (RuntimeException e) {
            return List.of();
        }
    }
}