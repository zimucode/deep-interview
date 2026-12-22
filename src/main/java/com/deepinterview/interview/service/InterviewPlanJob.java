package com.deepinterview.interview.service;

import com.deepinterview.ai.AiPurpose;
import com.deepinterview.ai.AiResponse;
import com.deepinterview.interview.ai.InterviewJson;
import com.deepinterview.interview.ai.InterviewPlanDraft;
import com.deepinterview.interview.domain.InterviewDifficulty;
import com.deepinterview.interview.domain.InterviewState;
import com.deepinterview.interview.domain.InterviewStatus;
import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.skilltree.domain.KnowledgeNodeRecord;
import com.deepinterview.skilltree.domain.SkillTreeRecord;
import com.deepinterview.skilltree.mapper.KnowledgeNodeMapper;
import com.deepinterview.skilltree.mapper.SkillTreeMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 异步生成面试计划：验证失败或调用失败最多重试一次；最终仍失败则置 PLAN_FAILED。
 */
@Component
public class InterviewPlanJob {

    private static final Logger log = LoggerFactory.getLogger(InterviewPlanJob.class);

    private final InterviewActiveStore activeStore;
    private final InterviewAgentService agentService;
    private final ObjectMapper objectMapper;
    private final SkillTreeMapper skillTreeMapper;
    private final KnowledgeNodeMapper knowledgeNodeMapper;
    private final int maxResumeChars;

    public InterviewPlanJob(InterviewActiveStore activeStore, InterviewAgentService agentService,
                            ObjectMapper objectMapper,
                            SkillTreeMapper skillTreeMapper, KnowledgeNodeMapper knowledgeNodeMapper,
                            @Value("${app.ai.max-resume-chars:20000}") int maxResumeChars) {
        this.activeStore = activeStore;
        this.agentService = agentService;
        this.objectMapper = objectMapper;
        this.skillTreeMapper = skillTreeMapper;
        this.knowledgeNodeMapper = knowledgeNodeMapper;
        this.maxResumeChars = maxResumeChars;
    }

    @Async("interviewPlanExecutor")
    public void generate(Long userId, Long sessionId) {
        InterviewState state = activeStore.get(sessionId);
        if (state == null || !userId.equals(state.userId)) {
            log.warn("面试会话不存在，放弃生成计划: sessionId={} userId={}", sessionId, userId);
            return;
        }
        InterviewDifficulty difficulty = InterviewDifficulty.parse(state.difficulty);
        if (difficulty == null) {
            state.status = InterviewStatus.PLAN_FAILED;
            activeStore.save(state);
            return;
        }
        ResumeContent snapshot = state.resumeSnapshot;
        List<String> anchors = anchorsOf(snapshot);
        boolean hasProjects = !anchors.isEmpty();
        int basic = difficulty.basicCount() + (hasProjects ? 0 : difficulty.projectCount());
        int project = hasProjects ? difficulty.projectCount() : 0;

        // 选了知识树时按候选池出题（interview.plan.v2）；无树或树不可用则回退旧白名单逻辑。
        PlanTreeContext treeContext = buildTreeContext(state.skillTreeId, basic);

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("direction", state.direction);
        input.put("difficulty", difficulty.name());
        input.put("baseDifficulty", difficulty.baseDifficulty());
        input.put("questionCount", difficulty.questionCount());
        input.put("basic", basic);
        input.put("project", project);
        input.put("scenario", difficulty.scenarioCount());
        input.put("concurrency", difficulty.concurrencyCount());
        input.put("resumeAnchors", anchors);
        if (treeContext != null) {
            input.put("modules", treeContext.moduleCodes());
            input.put("candidatePool", treeContext.candidatePool());
        }

        String inputJson;
        String resumeJson;
        try {
            inputJson = objectMapper.writeValueAsString(input);
            resumeJson = objectMapper.writeValueAsString(snapshot);
        } catch (RuntimeException e) {
            state.status = InterviewStatus.PLAN_FAILED;
            activeStore.save(state);
            return;
        }
        String fullResumeJson = resumeJson;
        String promptResumeJson = resumeJson.length() > maxResumeChars
                ? resumeJson.substring(0, maxResumeChars) + "\n...(truncated)" : resumeJson;

        boolean success = false;
        for (int attempt = 0; attempt < 2 && !success; attempt++) {
            AiResponse response;
            try {
                response = agentService.complete(userId, sessionId, AiPurpose.PLAN,
                        InterviewPrompts.PLAN_VERSION, InterviewPrompts.planSystem(),
                        InterviewPrompts.planUser(inputJson, promptResumeJson));
            } catch (RuntimeException e) {
                log.warn("面试计划模型调用失败 sessionId={}: {}", sessionId, e.getMessage());
                continue;
            }
            state.modelCallCount++;
            state.tokenUsed += response.totalTokens();
            try {
                String json = InterviewJson.extractJson(response.content());
                if (json == null) {
                    throw new InterviewValidationException("计划输出不是 JSON");
                }
                InterviewPlanDraft draft = objectMapper.readValue(json, InterviewPlanDraft.class);
                state.plan = InterviewPlanValidator.validateAndBuild(
                        draft, difficulty, fullResumeJson, anchors, treeContext);
                state.status = InterviewStatus.PLAN_READY;
                state.version++;
                activeStore.save(state);
                success = true;
            } catch (RuntimeException e) {
                log.warn("面试计划校验失败 sessionId={} attempt={}: {}", sessionId, attempt + 1, e.getMessage());
            }
        }
        if (!success) {
            state.status = InterviewStatus.PLAN_FAILED;
            state.version++;
            activeStore.save(state);
        }
    }

    /**
     * 从所选树筛候选知识点池：约基础题量 3 倍，按模块轮转保证覆盖面；
     * 只给模型精简视图（code/name/module/核心要点/常见考法），不给整棵树。
     * 掌握度就绪后在此按掌握度加权（执行计划 4.1）。
     */
    private PlanTreeContext buildTreeContext(Long treeId, int basicCount) {
        if (treeId == null) {
            return null;
        }
        SkillTreeRecord tree = skillTreeMapper.findById(treeId);
        if (tree == null || !"ACTIVE".equals(tree.status())) {
            return null;
        }
        List<KnowledgeNodeRecord> nodes = knowledgeNodeMapper.findByTreeId(treeId);
        List<KnowledgeNodeRecord> categories = new ArrayList<>();
        Map<Long, List<KnowledgeNodeRecord>> leavesByParent = new LinkedHashMap<>();
        for (KnowledgeNodeRecord node : nodes) {
            if ("CATEGORY".equals(node.nodeType())) {
                categories.add(node);
            } else if ("LEAF".equals(node.nodeType()) && node.parentId() != null) {
                leavesByParent.computeIfAbsent(node.parentId(), key -> new ArrayList<>()).add(node);
            }
        }
        if (categories.isEmpty()) {
            return null;
        }
        int target = Math.max(basicCount * 3, basicCount);
        List<KnowledgeNodeRecord> pool = new ArrayList<>();
        for (int round = 0; pool.size() < target; round++) {
            boolean added = false;
            for (KnowledgeNodeRecord category : categories) {
                List<KnowledgeNodeRecord> leaves = leavesByParent.getOrDefault(category.id(), List.of());
                if (round < leaves.size()) {
                    pool.add(leaves.get(round));
                    added = true;
                    if (pool.size() >= target) {
                        break;
                    }
                }
            }
            if (!added) {
                break;
            }
        }
        if (pool.isEmpty()) {
            return null;
        }
        Map<Long, String> categoryCodeById = new LinkedHashMap<>();
        List<String> moduleCodes = new ArrayList<>();
        for (KnowledgeNodeRecord category : categories) {
            categoryCodeById.put(category.id(), category.code());
            moduleCodes.add(category.code());
        }
        Map<String, Long> nodeIdByCode = new LinkedHashMap<>();
        Map<String, String> moduleByCode = new LinkedHashMap<>();
        List<Map<String, Object>> views = new ArrayList<>();
        for (KnowledgeNodeRecord leaf : pool) {
            String moduleCode = categoryCodeById.get(leaf.parentId());
            nodeIdByCode.put(leaf.code(), leaf.id());
            moduleByCode.put(leaf.code(), moduleCode);
            views.add(poolView(leaf, moduleCode));
        }
        return new PlanTreeContext(treeId, moduleCodes, nodeIdByCode, moduleByCode, views);
    }

    private Map<String, Object> poolView(KnowledgeNodeRecord leaf, String moduleCode) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("code", leaf.code());
        view.put("name", leaf.name());
        view.put("module", moduleCode);
        if (leaf.attrsJson() != null && !leaf.attrsJson().isBlank()) {
            try {
                tools.jackson.databind.JsonNode attrs = objectMapper.readTree(leaf.attrsJson());
                copyStringArray(attrs, "corePoints", view);
                copyStringArray(attrs, "commonQuestions", view);
            } catch (RuntimeException e) {
                // 动态字段损坏时只给基础视图，不影响出题
            }
        }
        return view;
    }

    private void copyStringArray(tools.jackson.databind.JsonNode attrs, String key, Map<String, Object> view) {
        tools.jackson.databind.JsonNode node = attrs.get(key);
        if (node == null || !node.isArray()) {
            return;
        }
        List<String> values = new ArrayList<>();
        for (tools.jackson.databind.JsonNode item : node) {
            if (item.isTextual() && !item.asText().isBlank()) {
                values.add(item.asText());
            }
        }
        if (!values.isEmpty()) {
            view.put(key, values);
        }
    }

    private List<String> anchorsOf(ResumeContent snapshot) {
        List<String> anchors = new ArrayList<>();
        if (snapshot == null || snapshot.projects() == null) {
            return anchors;
        }
        for (ResumeContent.Project project : snapshot.projects()) {
            if (project != null && project.name() != null && !project.name().isBlank()) {
                anchors.add(project.name().trim());
            }
        }
        return anchors;
    }
}
