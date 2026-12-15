package com.deepinterview.interview.service;

import com.deepinterview.ai.AiPurpose;
import com.deepinterview.ai.AiResponse;
import com.deepinterview.interview.ai.InterviewJson;
import com.deepinterview.interview.ai.InterviewPlanDraft;
import com.deepinterview.interview.domain.InterviewDifficulty;
import com.deepinterview.interview.domain.InterviewState;
import com.deepinterview.interview.domain.InterviewStatus;
import com.deepinterview.resume.domain.ResumeContent;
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
    private final int maxResumeChars;

    public InterviewPlanJob(InterviewActiveStore activeStore, InterviewAgentService agentService,
                            ObjectMapper objectMapper,
                            @Value("${app.ai.max-resume-chars:20000}") int maxResumeChars) {
        this.activeStore = activeStore;
        this.agentService = agentService;
        this.objectMapper = objectMapper;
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
                        draft, difficulty, fullResumeJson, anchors);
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
