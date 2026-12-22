package com.deepinterview.interview.service;

import com.deepinterview.interview.ai.InterviewPlanDraft;
import com.deepinterview.interview.ai.PlanItemDraft;
import com.deepinterview.interview.domain.InterviewDifficulty;
import com.deepinterview.interview.domain.InterviewPhase;
import com.deepinterview.interview.domain.InterviewState;
import com.deepinterview.interview.domain.PlanItemStatus;
import com.deepinterview.interview.domain.PlanRubric;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 计划模型输出的服务端校验与状态对象构建。
 */
public final class InterviewPlanValidator {

    private InterviewPlanValidator() {
    }

    public static List<InterviewState.PlanItemState> validateAndBuild(
            InterviewPlanDraft draft, InterviewDifficulty difficulty,
            String snapshotJson, List<String> anchors) {
        return validateAndBuild(draft, difficulty, snapshotJson, anchors, null);
    }

    public static List<InterviewState.PlanItemState> validateAndBuild(
            InterviewPlanDraft draft, InterviewDifficulty difficulty,
            String snapshotJson, List<String> anchors, PlanTreeContext treeContext) {
        if (draft == null || draft.items() == null || draft.items().size() != difficulty.questionCount()) {
            throw new InterviewValidationException("计划题量必须等于 " + difficulty.questionCount());
        }
        boolean hasProjects = anchors != null && !anchors.isEmpty();
        int expectedProject = hasProjects ? difficulty.projectCount() : 0;
        int expectedBasic = difficulty.basicCount() + (hasProjects ? 0 : difficulty.projectCount());
        int basic = 0;
        int project = 0;
        int scenario = 0;
        int concurrency = 0;

        List<InterviewState.PlanItemState> result = new ArrayList<>();
        Set<String> basicModules = new HashSet<>();
        String normalizedSnapshot = normalize(snapshotJson);
        int index = 0;
        for (PlanItemDraft item : draft.items()) {
            index++;
            if (item == null || isBlank(item.sourceType()) || isBlank(item.module())
                    || isBlank(item.knowledgePoint()) || isBlank(item.questionIntent())) {
                throw new InterviewValidationException("计划第 " + index + " 题缺少必填字段");
            }
            String sourceType = item.sourceType().trim().toUpperCase(Locale.ROOT);
            String category = categoryOf(sourceType, item.module());
            if (category == null) {
                throw new InterviewValidationException("计划第 " + index + " 题的题型不合法");
            }
            String module = item.module().trim();
            Long knowledgeNodeId = null;
            if ("BASIC".equals(category)) {
                String normalizedModule = normalizeBasicModule(module, treeContext);
                String code = isBlank(item.knowledgePointCode()) ? null : item.knowledgePointCode().trim();
                if (normalizedModule == null && treeContext != null && code != null) {
                    // 模型模块写错但编码合法时，按池内编码恢复模块
                    normalizedModule = treeContext.moduleByCode().get(code);
                }
                if (normalizedModule == null) {
                    throw new InterviewValidationException("计划第 " + index + " 题的基础模块不合法");
                }
                module = normalizedModule;
                if (treeContext != null && code != null) {
                    // 编码不在候选池白名单内置空，不因此失败整份计划
                    knowledgeNodeId = treeContext.nodeIdByCode().get(code);
                }
                basicModules.add(module);
                basic++;
            } else if ("PROJECT".equals(category)) {
                project++;
                if (isBlank(item.sourceRef())
                        || normalizedSnapshot == null
                        || !normalizedSnapshot.contains(normalize(item.sourceRef()))) {
                    throw new InterviewValidationException("计划第 " + index + " 题的项目引用不在简历快照中");
                }
            } else if ("CONCURRENCY".equals(category)) {
                module = "CONCURRENCY";
                concurrency++;
            } else {
                module = "SCENARIO";
                scenario++;
            }

            Integer itemDifficulty = item.difficulty();
            if (itemDifficulty == null || itemDifficulty < 1 || itemDifficulty > 5
                    || itemDifficulty < Math.max(1, difficulty.baseDifficulty() - 1)
                    || itemDifficulty > Math.min(5, difficulty.baseDifficulty() + 1)) {
                throw new InterviewValidationException("计划第 " + index + " 题难度不合法");
            }
            boolean allowFollowUp = Boolean.TRUE.equals(item.allowFollowUp());
            int maxFollowUp = 0;
            List<String> pool = new ArrayList<>();
            if (allowFollowUp) {
                int rawMax = item.maxFollowUp() == null ? 3 : item.maxFollowUp();
                maxFollowUp = Math.min(3, Math.max(1, rawMax));
                if (item.followUpPool() == null || item.followUpPool().size() < 2
                        || item.followUpPool().size() > 4) {
                    throw new InterviewValidationException("计划第 " + index + " 题的追问方向池须为2~4个");
                }
                for (String direction : item.followUpPool()) {
                    if (!isBlank(direction)) {
                        pool.add(direction.trim());
                    }
                }
                if (pool.size() < 2) {
                    throw new InterviewValidationException("计划第 " + index + " 题的追问方向池为空");
                }
            }
            PlanRubric rubric = normalizeRubric(item.rubric());
            if (rubric.corePoints().isEmpty()) {
                throw new InterviewValidationException("计划第 " + index + " 题缺少核心评分点");
            }
            int minutes = item.estimateMinutes() == null ? 0 : Math.max(0, item.estimateMinutes());
            InterviewState.PlanItemState state = new InterviewState.PlanItemState();
            state.seq = index;
            state.module = module;
            state.knowledgePoint = item.knowledgePoint().trim();
            state.knowledgeNodeId = knowledgeNodeId;
            state.questionIntent = item.questionIntent().trim();
            state.difficulty = itemDifficulty;
            state.allowFollowUp = allowFollowUp;
            state.maxFollowUp = maxFollowUp;
            state.followUpPool = pool;
            state.sourceType = sourceType;
            state.sourceRef = isBlank(item.sourceRef()) ? null : item.sourceRef().trim();
            state.expectedSeconds = minutes * 60;
            state.rubric = rubric;
            state.phase = phaseOf(category);
            state.status = PlanItemStatus.PENDING;
            result.add(state);
        }
        if (basic != expectedBasic || project != expectedProject
                || scenario != difficulty.scenarioCount()
                || concurrency != difficulty.concurrencyCount()) {
            throw new InterviewValidationException("计划题型配比不符合当前难度要求");
        }
        if (basicModules.size() < Math.min(3, basic)) {
            throw new InterviewValidationException("基础题至少覆盖 3 个模块");
        }
        return result;
    }

    private static String categoryOf(String sourceType, String module) {
        return switch (sourceType) {
            case "TECH_TOPIC" -> "BASIC";
            case "RESUME_PROJECT" -> "PROJECT";
            case "SCENARIO" -> isConcurrency(module) ? "CONCURRENCY" : "SCENARIO";
            case "COMPREHENSIVE" -> isConcurrency(module) ? "CONCURRENCY" : "SCENARIO";
            default -> null;
        };
    }

    private static boolean isConcurrency(String module) {
        if (module == null) {
            return false;
        }
        String value = module.trim().toUpperCase(Locale.ROOT);
        return value.contains("CONCURRENCY") || value.contains("并发");
    }

    private static String normalizeBasicModule(String module, PlanTreeContext treeContext) {
        String value = module.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        if (treeContext != null) {
            // 有树时模块以树的 CATEGORY 编码为准，不再硬编码
            return treeContext.moduleCodes().contains(value) ? value : null;
        }
        if (value.contains("JAVA") || value.contains("基础")) {
            return "JAVA_BASIC";
        }
        if (value.contains("COLLECTION") || value.contains("集合")) {
            return "COLLECTION";
        }
        if (value.contains("JVM")) {
            return "JVM";
        }
        if (value.contains("SPRING")) {
            return "SPRING";
        }
        if (value.contains("MYSQL")) {
            return "MYSQL";
        }
        return null;
    }

    private static PlanRubric normalizeRubric(PlanRubric rubric) {
        if (rubric == null) {
            return new PlanRubric(List.of(), List.of());
        }
        List<String> core = new ArrayList<>();
        if (rubric.corePoints() != null) {
            for (String point : rubric.corePoints()) {
                if (!isBlank(point)) {
                    core.add(point.trim());
                }
            }
        }
        List<String> extra = new ArrayList<>();
        if (rubric.extraPoints() != null) {
            for (String point : rubric.extraPoints()) {
                if (!isBlank(point)) {
                    extra.add(point.trim());
                }
            }
        }
        return new PlanRubric(core, extra);
    }

    private static String phaseOf(String category) {
        return switch (category) {
            case "PROJECT" -> InterviewPhase.RESUME.name();
            case "BASIC" -> InterviewPhase.TECHNICAL.name();
            default -> InterviewPhase.SCENARIO.name();
        };
    }

    private static String normalize(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    /**
     * 项目题的 sourceRef 校验也需要 snapshot 原文；这里供 Job 生成 anchors 使用。
     */
    public static List<String> anchors(List<String> projectNames) {
        if (projectNames == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String name : projectNames) {
            if (!isBlank(name)) {
                result.add(name.trim());
            }
        }
        return result;
    }
}
