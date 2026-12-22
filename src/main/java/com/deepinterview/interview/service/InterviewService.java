package com.deepinterview.interview.service;

import com.deepinterview.ai.AiPurpose;
import com.deepinterview.ai.AiResponse;
import com.deepinterview.ai.service.AiClientRouter;
import com.deepinterview.interview.ai.InterviewJson;
import com.deepinterview.interview.ai.TurnEvaluationDraft;
import com.deepinterview.interview.domain.InterviewBudget;
import com.deepinterview.interview.domain.InterviewDifficulty;
import com.deepinterview.interview.domain.InterviewPhase;
import com.deepinterview.interview.domain.InterviewState;
import com.deepinterview.interview.domain.InterviewStatus;
import com.deepinterview.interview.domain.PaceAction;
import com.deepinterview.interview.domain.PlanItemStatus;
import com.deepinterview.interview.domain.TurnRole;
import com.deepinterview.interview.domain.TurnType;
import com.deepinterview.interview.mapper.InterviewPlanItemRecord;
import com.deepinterview.interview.mapper.InterviewSessionRecord;
import com.deepinterview.interview.mapper.InterviewTurnRecord;
import com.deepinterview.interview.web.InterviewDtos;
import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.resume.service.ResumeService;
import com.deepinterview.resume.web.ResumeDetailResponse;
import com.deepinterview.skilltree.domain.SkillTreeRecord;
import com.deepinterview.skilltree.service.SkillTreeService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * 模拟面试业务：创建会话、异步计划、开始、回答、提示、跳过、结束与归档。
 */
@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);
    private static final int MAX_ANSWER_LENGTH = 4000;
    private static final int RECENT_TURN_LIMIT = 8;

    private final ResumeService resumeService;
    private final InterviewActiveStore activeStore;
    private final InterviewArchiveService archiveService;
    private final InterviewAgentService agentService;
    private final InterviewPlanJob planJob;
    private final AiClientRouter aiClientRouter;
    private final SkillTreeService skillTreeService;
    private final ObjectMapper objectMapper;
    private final int maxModelCalls;
    private final int maxTokens;
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();

    public InterviewService(ResumeService resumeService, InterviewActiveStore activeStore,
                            InterviewArchiveService archiveService, InterviewAgentService agentService,
                            InterviewPlanJob planJob, AiClientRouter aiClientRouter,
                            SkillTreeService skillTreeService, ObjectMapper objectMapper,
                            @Value("${app.interview.max-model-calls:80}") int maxModelCalls,
                            @Value("${app.interview.max-tokens:150000}") int maxTokens) {
        this.resumeService = resumeService;
        this.activeStore = activeStore;
        this.archiveService = archiveService;
        this.agentService = agentService;
        this.planJob = planJob;
        this.aiClientRouter = aiClientRouter;
        this.skillTreeService = skillTreeService;
        this.objectMapper = objectMapper;
        this.maxModelCalls = maxModelCalls;
        this.maxTokens = maxTokens;
    }

    public InterviewDtos.OptionsResponse options() {
        List<InterviewDtos.DifficultyOption> difficulties = new ArrayList<>();
        for (InterviewDifficulty difficulty : InterviewDifficulty.values()) {
            difficulties.add(new InterviewDtos.DifficultyOption(
                    difficulty.name(), difficulty.label(), difficulty.questionCount(),
                    difficulty.baseDifficulty(), new InterviewDtos.Mix(
                    difficulty.basicCount(), difficulty.projectCount(),
                    difficulty.scenarioCount(), difficulty.concurrencyCount())));
        }
        return new InterviewDtos.OptionsResponse(
                List.of(new InterviewDtos.Option("JAVA_BACKEND", "Java 后端")), difficulties);
    }

    public List<InterviewDtos.SummaryResponse> list(Long userId) {
        LocalDateTime now = LocalDateTime.now();
        List<InterviewDtos.SummaryResponse> result = new ArrayList<>();
        for (InterviewState state : activeStore.listByUser(userId)) {
            result.add(toSummary(state, now));
        }
        for (InterviewSessionRecord record : archiveService.list(userId)) {
            result.add(toSummary(record));
        }
        result.sort(Comparator.comparing(InterviewDtos.SummaryResponse::createdAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    public InterviewDtos.DetailResponse create(Long userId, InterviewDtos.CreateRequest request) {
        if (request == null || request.resumeId() == null) {
            throw new InterviewValidationException("请选择一份可用的简历");
        }
        InterviewDifficulty difficulty = InterviewDifficulty.parse(request.difficulty());
        if (difficulty == null) {
            throw new InterviewValidationException("请选择校招初级、社招中级或社招高级");
        }
        String direction = normalizeDirection(request.direction());
        ResumeDetailResponse resume = resumeService.get(userId, request.resumeId());
        if (!"READY".equals(resume.status())) {
            throw new InterviewConflictException("请选择状态为可用的简历");
        }
        if (resume.confirmed() == null || !resume.confirmed().hasContent()) {
            throw new InterviewConflictException("所选简历内容为空，请先完善并确认");
        }
        aiClientRouter.requireConfigured(userId);

        // 选树可选：传了必须 ACTIVE 且本人可见；不传回退旧白名单出题（兼容）。
        Long skillTreeId = null;
        if (request.skillTreeId() != null) {
            SkillTreeRecord tree = skillTreeService.findVisible(userId, request.skillTreeId());
            if (!"ACTIVE".equals(tree.status())) {
                throw new InterviewConflictException("所选知识树不可用，请换一棵或先确认启用");
            }
            skillTreeId = tree.id();
        }

        InterviewState state = new InterviewState();
        state.sessionId = activeStore.nextSessionId();
        state.userId = userId;
        state.status = InterviewStatus.CREATED;
        state.phase = InterviewPhase.OPENING;
        state.direction = direction;
        state.difficulty = difficulty.name();
        state.resumeId = resume.id();
        state.resumeName = resume.name();
        state.resumeSnapshot = resume.confirmed();
        state.skillTreeId = skillTreeId;
        state.budget = new InterviewBudget(difficulty.questionCount(), 3, maxModelCalls, maxTokens);
        state.createdAt = LocalDateTime.now();
        state.version = 0;
        activeStore.save(state);

        InterviewDtos.DetailResponse response = toDetail(state, LocalDateTime.now());
        planJob.generate(userId, state.sessionId);
        return response;
    }

    public InterviewDtos.DetailResponse get(Long userId, Long id) {
        InterviewState active = activeStore.get(id);
        if (active != null && userId.equals(active.userId)) {
            return toDetail(active, LocalDateTime.now());
        }
        InterviewSessionRecord record = archiveService.find(userId, id);
        if (record != null) {
            return toArchivedDetail(record);
        }
        throw new InterviewNotFoundException("面试会话不存在或已被删除");
    }

    public InterviewDtos.DetailResponse retryPlan(Long userId, Long id) {
        InterviewState state = requireActive(userId, id);
        if (state.status != InterviewStatus.PLAN_FAILED) {
            throw new InterviewConflictException("只有计划生成失败的状态才能重试");
        }
        aiClientRouter.requireConfigured(userId);
        state.status = InterviewStatus.CREATED;
        state.version++;
        state.plan = new ArrayList<>();
        activeStore.save(state);
        InterviewDtos.DetailResponse response = toDetail(state, LocalDateTime.now());
        planJob.generate(userId, id);
        return response;
    }

    /**
     * 开始面试：先在模型侧准备好首题，成功后才写 started_at / IN_PROGRESS。
     * 生成失败时状态仍为 PLAN_READY，可重新 start。
     */
    public InterviewDtos.DetailResponse start(Long userId, Long id) {
        Object lock = lockFor(id);
        InterviewState state;
        InterviewState.PlanItemState first;
        synchronized (lock) {
            state = requireActive(userId, id);
            if (state.status != InterviewStatus.PLAN_READY) {
                throw new InterviewConflictException("面试当前不能开始");
            }
            if (state.processing) {
                throw new InterviewConflictException("面试正在处理中，请稍候");
            }
            first = firstPending(state);
            if (first == null) {
                throw new InterviewConflictException("面试计划为空，无法开始");
            }
            // 与 create 一致：未配置可用模型时先给出明确引导，避免首题生成中途才失败
            aiClientRouter.requireConfigured(userId);
            state.processing = true;
            state.version++;
            activeStore.save(state);
        }
        try {
            String text = completeSpeaker(state, "START", itemJson(first), null, null,
                    recentTurnsText(state));
            LocalDateTime now = LocalDateTime.now();
            state.startedAt = now;
            state.status = InterviewStatus.IN_PROGRESS;
            state.currentItemSeq = first.seq;
            state.followUpCount = 0;
            state.mainAsked = 1;
            state.phase = parsePhase(first.phase);
            first.status = PlanItemStatus.ASKED;
            state.askedQuestions.add(first.knowledgePoint);
            addTurn(state, first.seq, TurnRole.INTERVIEWER, TurnType.QUESTION, text, null, null);
            state.processing = false;
            state.version++;
            activeStore.save(state);
            return toDetail(state, LocalDateTime.now());
        } catch (RuntimeException e) {
            clearProcessing(id);
            throw e;
        }
    }

    /**
     * 提交回答后执行：评估 → 决策 → 流式生成下一条面试官消息 → 落 Redis；
     * 结束时归档到 MySQL 并删除 Redis 活动态。
     */
    public void submitAnswer(Long userId, Long id, String clientMessageId, String content,
                             InterviewStreamSink sink) {
        validateAnswer(clientMessageId, content);
        Object lock = lockFor(id);
        InterviewState state;
        InterviewState.TurnState answer;
        synchronized (lock) {
            state = requireActive(userId, id);
            if (state.status != InterviewStatus.IN_PROGRESS) {
                throw new InterviewConflictException("面试当前不在进行中");
            }
            InterviewState.TurnState existing = state.findTurnByClientMessageId(clientMessageId);
            if (existing != null) {
                InterviewState.TurnState reply = findInterviewerReplyAfter(state, existing.seq);
                if (reply != null) {
                    replayResponse(state, reply, sink);
                    return;
                }
                if (state.processing) {
                    throw new InterviewConflictException("这条回答正在处理中，请稍候");
                }
                state.processing = true;
                state.version++;
                activeStore.save(state);
                answer = existing;
            } else {
                if (state.processing) {
                    throw new InterviewConflictException("上一条回答正在处理中，请稍候");
                }
                answer = new InterviewState.TurnState();
                answer.seq = state.nextTurnSeq();
                answer.planItemSeq = state.currentItemSeq;
                answer.role = TurnRole.CANDIDATE;
                answer.turnType = TurnType.ANSWER;
                answer.content = content.trim();
                answer.clientMessageId = clientMessageId;
                answer.createdAt = LocalDateTime.now();
                state.turns.add(answer);
                state.processing = true;
                state.version++;
                activeStore.save(state);
            }
        }
        try {
            processAnswer(state, answer, sink);
        } catch (RuntimeException e) {
            log.error("处理面试回答失败 sessionId={} turnSeq={}: {}", id, answer.seq, e.getMessage());
            clearProcessing(id);
            sink.emit("error", errorMap("面试评估暂时失败，请稍后重试", true));
        }
    }

    private void processAnswer(InterviewState state, InterviewState.TurnState answer,
                               InterviewStreamSink sink) {
        InterviewState.PlanItemState item = state.itemBySeq(state.currentItemSeq);
        if (item == null) {
            throw new IllegalStateException("当前没有正在进行的计划项");
        }
        TurnEvaluationDraft draft = evaluateWithRetry(state, item, answer);

        List<TurnEvaluationDraft.Evidence> validEvidence =
                filterValidEvidence(state, draft.evidence());
        boolean severe = draft.conduct() != null && draft.conduct().severe();
        boolean conductValid = severe && validConductQuote(state, draft.conduct());
        String action = normalizeAction(draft.suggestedAction());
        String direction = trimToNull(draft.suggestedDirection());
        boolean directionValid = direction != null && item.followUpPool != null
                && item.followUpPool.contains(direction);
        boolean dontKnow = draft.signals() != null && draft.signals().meansDontKnow();
        boolean offTopic = draft.signals() != null && draft.signals().meansOffTopic();
        PaceController.Decision decision = PaceController.decide(new PaceController.Input(
                severe, conductValid, action, direction, directionValid,
                item.allowFollowUp, state.followUpCount, item.maxFollowUp, dontKnow, offTopic));

        InterviewState.EvaluationState evaluation = new InterviewState.EvaluationState();
        evaluation.turnSeq = answer.seq;
        evaluation.planItemSeq = item.seq;
        evaluation.score = draft.score();
        evaluation.suggestedAction = action;
        evaluation.suggestedDirection = direction;
        Map<String, List<String>> rubricSplit = splitRubricHits(item, draft, answer);
        evaluation.hitPointsJson = writeJson(rubricSplit.get("hit"));
        evaluation.missedPointsJson = writeJson(rubricSplit.get("missed"));
        evaluation.evidenceJson = writeJson(validEvidence);
        evaluation.signalsJson = draft.signals() == null ? null : writeJson(draft.signals());
        evaluation.actionTaken = decision.action().name();
        evaluation.schemaVersion = InterviewPrompts.EVALUATION_VERSION;
        evaluation.createdAt = LocalDateTime.now();
        if (draft.conduct() != null) {
            evaluation.conductSeverity = draft.conduct().severity();
            evaluation.conductReason = draft.conduct().reason();
            evaluation.conductQuote = draft.conduct().quote();
            evaluation.conductEvidenceTurnSeq = draft.conduct().evidenceTurnSeq();
        }
        state.evaluations.removeIf(e -> e.turnSeq == answer.seq);
        state.evaluations.add(evaluation);

        if (decision.action() == PaceAction.FOLLOW_UP) {
            String text = streamSpeaker(state, "FOLLOW_UP", itemJson(item), answer.content,
                    direction, recentTurnsText(state), sink);
            InterviewState.TurnState reply = addTurn(state, item.seq, TurnRole.INTERVIEWER,
                    TurnType.FOLLOW_UP, text, null, direction);
            state.followUpCount++;
            state.followupUsed++;
            finishTurn(state, "FOLLOW_UP", reply.seq, sink);
            return;
        }

        if (decision.action() == PaceAction.END) {
            closeAndFinish(state, item, answer, "CONDUCT_END", "END", false, sink);
            return;
        }

        InterviewState.PlanItemState next = nextPending(state, item.seq);
        if (next == null) {
            item.status = PlanItemStatus.DONE;
            closeAndFinish(state, item, answer, "QUESTIONS_DONE", "NEXT", true, sink);
            return;
        }
        String text = streamSpeaker(state, "NEXT", itemJson(next), answer.content,
                null, recentTurnsText(state), sink);
        item.status = PlanItemStatus.DONE;
        state.currentItemSeq = next.seq;
        state.followUpCount = 0;
        state.mainAsked++;
        state.phase = parsePhase(next.phase);
        next.status = PlanItemStatus.ASKED;
        state.askedQuestions.add(next.knowledgePoint);
        InterviewState.TurnState reply = addTurn(state, next.seq, TurnRole.INTERVIEWER,
                TurnType.QUESTION, text, null, null);
        finishTurn(state, "NEXT", reply.seq, sink);
    }

    private TurnEvaluationDraft evaluateWithRetry(InterviewState state, InterviewState.PlanItemState item,
                                                  InterviewState.TurnState answer) {
        String contextJson = evalContextJson(state, item, answer);
        TurnEvaluationDraft accepted = null;
        for (int attempt = 0; attempt < 2 && accepted == null; attempt++) {
            AiResponse response = agentService.complete(state.userId, state.sessionId,
                    AiPurpose.EVALUATION, InterviewPrompts.EVALUATION_VERSION,
                    InterviewPrompts.evaluationSystem(),
                    InterviewPrompts.evaluationUser(contextJson, answer.content));
            accountCall(state, response);
            try {
                String json = InterviewJson.extractJson(response.content());
                if (json == null) {
                    log.warn("面试评估输出不是 JSON sessionId={} attempt={}", state.sessionId, attempt + 1);
                    continue;
                }
                TurnEvaluationDraft draft = objectMapper.readValue(json, TurnEvaluationDraft.class);
                if (!isValidEvaluation(draft)) {
                    log.warn("面试评估结构不合法 sessionId={} attempt={}", state.sessionId, attempt + 1);
                    continue;
                }
                String parsedAction = normalizeAction(draft.suggestedAction());
                boolean requiresDirection = "FOLLOW_UP".equals(parsedAction)
                        && item.allowFollowUp && state.followUpCount < item.maxFollowUp;
                String direction = trimToNull(draft.suggestedDirection());
                boolean directionValid = direction != null && item.followUpPool.contains(direction);
                if (requiresDirection && !directionValid && attempt == 0) {
                    log.warn("面试评估追问方向不在方向池内，重试 sessionId={}", state.sessionId);
                    continue;
                }
                accepted = draft;
            } catch (RuntimeException e) {
                log.warn("面试评估解析失败 sessionId={} attempt={}: {}",
                        state.sessionId, attempt + 1, e.getMessage());
            }
        }
        if (accepted == null) {
            throw new IllegalStateException("评估模型输出无法解析或校验失败");
        }
        return accepted;
    }

    public InterviewDtos.DetailResponse hint(Long userId, Long id) {
        Object lock = lockFor(id);
        InterviewState state;
        InterviewState.PlanItemState item;
        synchronized (lock) {
            state = requireActive(userId, id);
            if (state.status != InterviewStatus.IN_PROGRESS) {
                throw new InterviewConflictException("面试当前不在进行中");
            }
            if (state.processing) {
                throw new InterviewConflictException("正在处理回答，请稍候");
            }
            item = state.currentItem();
            if (item == null) {
                throw new InterviewConflictException("当前没有可提示的题目");
            }
            if (state.currentItemHintUsed() > 0) {
                throw new InterviewConflictException("本题已经使用过提示");
            }
            state.processing = true;
            state.version++;
            activeStore.save(state);
        }
        try {
            String text = completeSpeaker(state, "HINT", itemJson(item), null, null,
                    recentTurnsText(state));
            addTurn(state, item.seq, TurnRole.INTERVIEWER, TurnType.HINT, text, null, null);
            state.hintUsed++;
            state.processing = false;
            state.version++;
            activeStore.save(state);
            return toDetail(state, LocalDateTime.now());
        } catch (RuntimeException e) {
            clearProcessing(id);
            throw e;
        }
    }

    public InterviewDtos.DetailResponse skip(Long userId, Long id) {
        Object lock = lockFor(id);
        InterviewState state;
        InterviewState.PlanItemState item;
        synchronized (lock) {
            state = requireActive(userId, id);
            if (state.status != InterviewStatus.IN_PROGRESS) {
                throw new InterviewConflictException("面试当前不在进行中");
            }
            if (state.processing) {
                throw new InterviewConflictException("正在处理回答，请稍候");
            }
            item = state.currentItem();
            if (item == null) {
                throw new InterviewConflictException("当前没有可跳过的题目");
            }
            state.processing = true;
            state.version++;
            activeStore.save(state);
        }
        try {
            InterviewState.PlanItemState next = nextPending(state, item.seq);
            if (next == null) {
                item.status = PlanItemStatus.SKIPPED;
                state.phase = InterviewPhase.CLOSING;
                state.endReason = "QUESTIONS_DONE";
                appendFixedClosingTurn(state);
                return completeAndArchive(state);
            }
            String text = completeSpeaker(state, "SKIP", itemJson(next), lastCandidateText(state),
                    null, recentTurnsText(state));
            item.status = PlanItemStatus.SKIPPED;
            state.currentItemSeq = next.seq;
            state.followUpCount = 0;
            state.mainAsked++;
            state.phase = parsePhase(next.phase);
            next.status = PlanItemStatus.ASKED;
            addTurn(state, next.seq, TurnRole.INTERVIEWER, TurnType.QUESTION, text, null, null);
            state.processing = false;
            state.version++;
            activeStore.save(state);
            return toDetail(state, LocalDateTime.now());
        } catch (RuntimeException e) {
            clearProcessing(id);
            throw e;
        }
    }

    public InterviewDtos.DetailResponse finish(Long userId, Long id) {
        Object lock = lockFor(id);
        synchronized (lock) {
            InterviewState state = requireActive(userId, id);
            if (state.status == InterviewStatus.FINISHED) {
                // 上一次归档失败后的重试
                archiveService.archive(state);
                activeStore.delete(state.sessionId, state.userId);
                InterviewSessionRecord record = archiveService.find(userId, state.sessionId);
                if (record != null) {
                    return toArchivedDetail(record);
                }
                throw new InterviewNotFoundException("面试会话不存在或已被删除");
            }
            if (state.status != InterviewStatus.IN_PROGRESS) {
                throw new InterviewConflictException("面试尚未开始或已经结束");
            }
            if (state.processing) {
                throw new InterviewConflictException("正在处理回答，请稍候");
            }
            state.processing = true;
            state.version++;
            state.phase = InterviewPhase.CLOSING;
            state.endReason = "USER_ENDED";
            appendFixedClosingTurn(state);
            try {
                return completeAndArchive(state);
            } catch (RuntimeException e) {
                clearProcessing(id);
                throw e;
            }
        }
    }

    public void delete(Long userId, Long id) {
        InterviewState active = activeStore.get(id);
        if (active != null && userId.equals(active.userId)) {
            activeStore.delete(id, userId);
            return;
        }
        if (archiveService.deleteArchived(userId, id)) {
            return;
        }
        throw new InterviewNotFoundException("面试会话不存在或已被删除");
    }

    private void closeAndFinish(InterviewState state, InterviewState.PlanItemState item,
                                InterviewState.TurnState answer, String endReason, String actionName,
                                boolean itemDone, InterviewStreamSink sink) {
        state.phase = InterviewPhase.CLOSING;
        if (itemDone) {
            item.status = PlanItemStatus.DONE;
        }
        String text = streamSpeaker(state, "END", itemJson(item), answer.content, null,
                recentTurnsText(state), sink);
        InterviewState.TurnState closing = addTurn(state, null, TurnRole.INTERVIEWER,
                TurnType.CLOSING, text, null, null);
        state.endReason = endReason;
        completeAndArchive(state);
        sink.emit("state", sseStateMap(state));
        sink.emit("done", doneMap(state, actionName, closing.seq));
    }

    private InterviewDtos.DetailResponse completeAndArchive(InterviewState state) {
        LocalDateTime now = LocalDateTime.now();
        state.status = InterviewStatus.FINISHED;
        state.endedAt = now;
        state.elapsedSeconds = state.computeElapsedSeconds(now);
        state.processing = false;
        state.version++;
        activeStore.save(state);
        archiveService.archive(state);
        activeStore.delete(state.sessionId, state.userId);
        InterviewSessionRecord record = archiveService.find(state.userId, state.sessionId);
        if (record != null) {
            return toArchivedDetail(record);
        }
        return toDetail(state, now);
    }

    private void finishTurn(InterviewState state, String actionName, int turnSeq, InterviewStreamSink sink) {
        state.processing = false;
        state.version++;
        activeStore.save(state);
        sink.emit("state", sseStateMap(state));
        sink.emit("done", doneMap(state, actionName, turnSeq));
    }

    private String streamSpeaker(InterviewState state, String action, String itemJson, String answer,
                                 String direction, String recentTurns, InterviewStreamSink sink) {
        AiResponse response = agentService.stream(state.userId, state.sessionId, AiPurpose.INTERVIEWER,
                InterviewPrompts.INTERVIEWER_VERSION, InterviewPrompts.interviewerSystem(),
                InterviewPrompts.interviewerUser(action, itemJson, answer, direction, recentTurns),
                delta -> {
                    if (delta != null && !delta.isEmpty()) {
                        Map<String, Object> data = new LinkedHashMap<>();
                        data.put("delta", delta);
                        sink.emit("message", data);
                    }
                });
        accountCall(state, response);
        String text = response.content();
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("面试官回复为空");
        }
        return text;
    }

    private String completeSpeaker(InterviewState state, String action, String itemJson, String answer,
                                   String direction, String recentTurns) {
        AiResponse response = agentService.complete(state.userId, state.sessionId, AiPurpose.INTERVIEWER,
                InterviewPrompts.INTERVIEWER_VERSION, InterviewPrompts.interviewerSystem(),
                InterviewPrompts.interviewerUser(action, itemJson, answer, direction, recentTurns));
        accountCall(state, response);
        String text = response.content();
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("面试官回复为空");
        }
        return text;
    }

    private void accountCall(InterviewState state, AiResponse response) {
        state.modelCallCount++;
        state.tokenUsed += response.totalTokens();
    }

    private InterviewState.TurnState addTurn(InterviewState state, Integer planItemSeq, TurnRole role,
                                             TurnType type, String content, String clientMessageId,
                                             String followupDirection) {
        InterviewState.TurnState turn = new InterviewState.TurnState();
        turn.seq = state.nextTurnSeq();
        turn.planItemSeq = planItemSeq;
        turn.role = role;
        turn.turnType = type;
        turn.content = content;
        turn.clientMessageId = clientMessageId;
        turn.createdAt = LocalDateTime.now();
        turn.followupDirection = followupDirection;
        state.turns.add(turn);
        return turn;
    }

    private void appendFixedClosingTurn(InterviewState state) {
        if (!state.turns.isEmpty()
                && state.turns.get(state.turns.size() - 1).turnType == TurnType.CLOSING) {
            return;
        }
        addTurn(state, null, TurnRole.INTERVIEWER, TurnType.CLOSING,
                "本次模拟面试到此结束，感谢你的参与。", null, null);
    }

    private InterviewState requireActive(Long userId, Long id) {
        InterviewState state = activeStore.get(id);
        if (state == null || !userId.equals(state.userId)) {
            throw new InterviewNotFoundException("面试会话不存在或已被删除");
        }
        return state;
    }

    private Object lockFor(Long id) {
        return locks.computeIfAbsent(id, key -> new Object());
    }

    private void clearProcessing(Long id) {
        InterviewState latest = activeStore.get(id);
        if (latest != null && latest.processing) {
            latest.processing = false;
            latest.version++;
            activeStore.save(latest);
        }
    }

    private InterviewState.PlanItemState firstPending(InterviewState state) {
        InterviewState.PlanItemState result = null;
        for (InterviewState.PlanItemState item : state.plan) {
            if (item.status == PlanItemStatus.PENDING
                    && (result == null || item.seq < result.seq)) {
                result = item;
            }
        }
        return result;
    }

    private InterviewState.PlanItemState nextPending(InterviewState state, int afterSeq) {
        InterviewState.PlanItemState result = null;
        for (InterviewState.PlanItemState item : state.plan) {
            if (item.status == PlanItemStatus.PENDING && item.seq > afterSeq
                    && (result == null || item.seq < result.seq)) {
                result = item;
            }
        }
        return result;
    }

    private InterviewState.TurnState findInterviewerReplyAfter(InterviewState state, int seq) {
        InterviewState.TurnState result = null;
        for (InterviewState.TurnState turn : state.turns) {
            if (turn.seq > seq && turn.role == TurnRole.INTERVIEWER
                    && (result == null || turn.seq < result.seq)) {
                result = turn;
            }
        }
        return result;
    }

    private void replayResponse(InterviewState state, InterviewState.TurnState reply,
                                InterviewStreamSink sink) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("delta", reply.content);
        sink.emit("message", message);
        sink.emit("state", sseStateMap(state));
        String action = switch (reply.turnType) {
            case FOLLOW_UP -> "FOLLOW_UP";
            case QUESTION -> "NEXT";
            case CLOSING -> "END";
            default -> reply.turnType.name();
        };
        sink.emit("done", doneMap(state, action, reply.seq));
    }

    private void validateAnswer(String clientMessageId, String content) {
        if (clientMessageId == null || clientMessageId.isBlank() || clientMessageId.length() > 64) {
            throw new InterviewValidationException("clientMessageId 不能为空且不能超过 64 个字符");
        }
        if (content == null || content.isBlank()) {
            throw new InterviewValidationException("回答内容不能为空");
        }
        if (content.length() > MAX_ANSWER_LENGTH) {
            throw new InterviewValidationException("回答不能超过 " + MAX_ANSWER_LENGTH + " 个字符");
        }
    }

    private boolean isValidEvaluation(TurnEvaluationDraft draft) {
        if (draft == null || draft.score() == null || draft.score() < 1 || draft.score() > 5) {
            return false;
        }
        String action = normalizeAction(draft.suggestedAction());
        return "FOLLOW_UP".equals(action) || "NEXT".equals(action) || "END".equals(action);
    }

    private List<TurnEvaluationDraft.Evidence> filterValidEvidence(
            InterviewState state, List<TurnEvaluationDraft.Evidence> evidence) {
        List<TurnEvaluationDraft.Evidence> result = new ArrayList<>();
        if (evidence == null) {
            return result;
        }
        for (TurnEvaluationDraft.Evidence item : evidence) {
            if (item == null || item.turnSeq() == null || item.quote() == null || item.quote().isBlank()) {
                continue;
            }
            InterviewState.TurnState turn = findTurn(state, item.turnSeq());
            if (turn != null && turn.role == TurnRole.CANDIDATE
                    && normalizeText(turn.content).contains(normalizeText(item.quote()))) {
                result.add(item);
            }
        }
        return result;
    }

    /**
     * 拆分逐点命中（interview.eval.v2）：point 必须在 corePoints 白名单内，
     * hit=true 的 quote 必须能在本轮回答中归一化子串匹配；漏报的点补进 missed。
     * rubricHits 缺失或全非法时 hit 为空、missed 为全部核心点，不失败整次评估。
     */
    private Map<String, List<String>> splitRubricHits(InterviewState.PlanItemState item,
                                                      TurnEvaluationDraft draft,
                                                      InterviewState.TurnState answer) {
        List<String> corePoints = new ArrayList<>();
        if (item.rubric != null && item.rubric.corePoints() != null) {
            for (String point : item.rubric.corePoints()) {
                if (point != null && !point.isBlank()) {
                    String trimmed = point.trim();
                    if (!corePoints.contains(trimmed)) {
                        corePoints.add(trimmed);
                    }
                }
            }
        }
        List<String> hit = new ArrayList<>();
        String normalizedAnswer = normalizeText(answer.content);
        for (TurnEvaluationDraft.RubricHit rubricHit : draft.rubricHits()) {
            if (rubricHit == null || rubricHit.point() == null || !Boolean.TRUE.equals(rubricHit.hit())) {
                continue;
            }
            String point = rubricHit.point().trim();
            if (!corePoints.contains(point) || hit.contains(point)) {
                continue;
            }
            if (rubricHit.quote() == null || rubricHit.quote().isBlank()
                    || !normalizedAnswer.contains(normalizeText(rubricHit.quote()))) {
                continue;
            }
            hit.add(point);
        }
        List<String> missed = new ArrayList<>(corePoints);
        missed.removeAll(hit);
        Map<String, List<String>> result = new LinkedHashMap<>();
        result.put("hit", hit);
        result.put("missed", missed);
        return result;
    }

    private boolean validConductQuote(InterviewState state, TurnEvaluationDraft.Conduct conduct) {
        if (conduct == null || conduct.quote() == null || conduct.quote().isBlank()) {
            return false;
        }
        String quote = normalizeText(conduct.quote());
        if (conduct.evidenceTurnSeq() != null) {
            InterviewState.TurnState turn = findTurn(state, conduct.evidenceTurnSeq());
            return turn != null && turn.role == TurnRole.CANDIDATE
                    && normalizeText(turn.content).contains(quote);
        }
        for (InterviewState.TurnState turn : state.turns) {
            if (turn.role == TurnRole.CANDIDATE && normalizeText(turn.content).contains(quote)) {
                return true;
            }
        }
        return false;
    }

    private InterviewState.TurnState findTurn(InterviewState state, int seq) {
        for (InterviewState.TurnState turn : state.turns) {
            if (turn.seq == seq) {
                return turn;
            }
        }
        return null;
    }

    private String normalizeAction(String action) {
        return action == null ? null : action.trim().toUpperCase(Locale.ROOT);
    }

    private String itemJson(InterviewState.PlanItemState item) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("seq", item.seq);
        map.put("module", item.module);
        map.put("knowledgePoint", item.knowledgePoint);
        map.put("questionIntent", item.questionIntent);
        map.put("difficulty", item.difficulty);
        map.put("sourceType", item.sourceType);
        map.put("sourceRef", item.sourceRef);
        map.put("allowFollowUp", item.allowFollowUp);
        map.put("maxFollowUp", item.maxFollowUp);
        map.put("followUpPool", item.followUpPool);
        map.put("rubric", item.rubric);
        return writeJson(map);
    }

    private String evalContextJson(InterviewState state, InterviewState.PlanItemState item,
                                   InterviewState.TurnState answer) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("answerTurnSeq", answer.seq);
        map.put("knowledgePoint", item.knowledgePoint);
        map.put("knowledgeNodeId", item.knowledgeNodeId);
        map.put("questionIntent", item.questionIntent);
        map.put("module", item.module);
        map.put("difficulty", item.difficulty);
        map.put("allowFollowUp", item.allowFollowUp);
        map.put("followUpCount", state.followUpCount);
        map.put("maxFollowUp", item.maxFollowUp);
        map.put("followUpPool", item.followUpPool);
        map.put("rubric", item.rubric);
        map.put("recentTurns", recentTurnViews(state));
        return writeJson(map);
    }

    private List<Map<String, Object>> recentTurnViews(InterviewState state) {
        int from = Math.max(0, state.turns.size() - RECENT_TURN_LIMIT);
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = from; i < state.turns.size(); i++) {
            InterviewState.TurnState turn = state.turns.get(i);
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("seq", turn.seq);
            view.put("role", turn.role == null ? null : turn.role.name());
            view.put("turnType", turn.turnType == null ? null : turn.turnType.name());
            view.put("content", turn.content == null ? "" : truncate(turn.content, 1000));
            list.add(view);
        }
        return list;
    }

    private String recentTurnsText(InterviewState state) {
        StringBuilder builder = new StringBuilder();
        for (Map<String, Object> turn : recentTurnViews(state)) {
            builder.append("[seq=").append(turn.get("seq"))
                    .append(" role=").append(turn.get("role"))
                    .append(" type=").append(turn.get("turnType")).append("] ")
                    .append(turn.get("content")).append('\n');
        }
        return builder.toString();
    }

    private String lastCandidateText(InterviewState state) {
        for (int i = state.turns.size() - 1; i >= 0; i--) {
            InterviewState.TurnState turn = state.turns.get(i);
            if (turn.role == TurnRole.CANDIDATE && turn.content != null) {
                return turn.content;
            }
        }
        return null;
    }

    private Map<String, Object> sseStateMap(InterviewState state) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("status", state.status == null ? null : state.status.name());
        map.put("phase", state.phase == null ? null : state.phase.name());
        map.put("mainAsked", state.mainAsked);
        map.put("mainTotal", state.budget == null ? state.plan.size() : state.budget.mainQuestions());
        map.put("followupsUsed", state.followupUsed);
        map.put("hintUsed", state.hintUsed);
        map.put("elapsedSeconds", state.endedAt != null
                ? state.elapsedSeconds : state.computeElapsedSeconds(LocalDateTime.now()));
        map.put("currentItemSeq", state.currentItem() == null ? null : state.currentItemSeq);
        map.put("currentItemHintUsed", state.currentItemHintUsed());
        map.put("currentItemFollowupsUsed", state.currentItemFollowupsUsed());
        return map;
    }

    private Map<String, Object> doneMap(InterviewState state, String action, Integer turnSeq) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("turnSeq", turnSeq);
        map.put("action", action);
        map.put("finished", state.status == InterviewStatus.FINISHED);
        map.put("sessionStatus", state.status == null ? null : state.status.name());
        map.put("endReason", state.endReason);
        return map;
    }

    private Map<String, Object> errorMap(String message, boolean retryable) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", "INTERVIEW_PROCESSING_ERROR");
        map.put("message", message);
        map.put("retryable", retryable);
        return map;
    }

    private InterviewDtos.SummaryResponse toSummary(InterviewState state, LocalDateTime now) {
        InterviewDifficulty difficulty = InterviewDifficulty.parse(state.difficulty);
        return new InterviewDtos.SummaryResponse(
                state.sessionId, state.direction, state.difficulty,
                difficulty == null ? state.difficulty : difficulty.label(),
                state.budget == null ? state.plan.size() : state.budget.mainQuestions(),
                state.status == null ? null : state.status.name(),
                state.phase == null ? null : state.phase.name(),
                state.resumeName, state.createdAt, state.startedAt, state.endedAt,
                elapsedOf(state, now), state.endReason, true);
    }

    private InterviewDtos.SummaryResponse toSummary(InterviewSessionRecord record) {
        InterviewDifficulty difficulty = InterviewDifficulty.parse(record.difficulty());
        InterviewBudget budget = readBudget(record.budgetJson());
        return new InterviewDtos.SummaryResponse(
                record.id(), record.direction(), record.difficulty(),
                difficulty == null ? record.difficulty() : difficulty.label(),
                budget == null ? 0 : budget.mainQuestions(),
                record.status(), record.phase(), archiveService.resumeName(record),
                record.createdAt(), record.startedAt(), record.endedAt(), record.elapsedSeconds(),
                record.endReason(), false);
    }

    private InterviewDtos.DetailResponse toDetail(InterviewState state, LocalDateTime now) {
        InterviewDifficulty difficulty = InterviewDifficulty.parse(state.difficulty);
        List<InterviewDtos.PlanItemOverview> plan = new ArrayList<>();
        for (InterviewState.PlanItemState item : state.plan) {
            plan.add(new InterviewDtos.PlanItemOverview(
                    item.seq, item.module, item.knowledgePoint, item.phase, item.sourceType,
                    item.sourceRef, item.expectedSeconds, item.maxFollowUp, item.allowFollowUp));
        }
        List<InterviewDtos.Turn> turns = new ArrayList<>();
        for (InterviewState.TurnState turn : state.turns) {
            turns.add(new InterviewDtos.Turn(
                    null, turn.seq, turn.planItemSeq,
                    turn.role == null ? null : turn.role.name(),
                    turn.turnType == null ? null : turn.turnType.name(),
                    turn.content, turn.createdAt, turn.followupDirection));
        }
        boolean hasCurrent = state.currentItem() != null;
        InterviewDtos.Progress progress = new InterviewDtos.Progress(
                state.mainAsked, state.budget == null ? state.plan.size() : state.budget.mainQuestions(),
                state.followupUsed, state.hintUsed,
                hasCurrent ? state.currentItemSeq : null,
                state.currentItemHintUsed(), state.currentItemFollowupsUsed());
        return new InterviewDtos.DetailResponse(
                state.sessionId, state.direction, state.difficulty,
                difficulty == null ? state.difficulty : difficulty.label(),
                state.status == null ? null : state.status.name(),
                state.phase == null ? null : state.phase.name(),
                state.resumeId, state.resumeName,
                state.budget == null ? state.plan.size() : state.budget.mainQuestions(),
                state.createdAt, state.startedAt, state.endedAt, elapsedOf(state, now),
                state.endReason, state.budget, plan, progress, turns, state.processing);
    }

    private InterviewDtos.DetailResponse toArchivedDetail(InterviewSessionRecord record) {
        List<InterviewPlanItemRecord> planRecords = archiveService.planItems(record.id());
        List<InterviewTurnRecord> turnRecords = archiveService.turns(record.id());
        Map<Long, Integer> seqByPlanId = new LinkedHashMap<>();
        List<InterviewDtos.PlanItemOverview> plan = new ArrayList<>();
        Integer currentItemSeq = null;
        for (InterviewPlanItemRecord item : planRecords) {
            seqByPlanId.put(item.id(), item.seq());
            plan.add(new InterviewDtos.PlanItemOverview(
                    item.seq(), item.module(), item.knowledgePoint(), item.phase(), item.sourceType(),
                    item.sourceRef(), item.expectedSeconds(), item.maxFollowups(),
                    Boolean.TRUE.equals(item.allowFollowUp())));
            if ("ASKED".equals(item.status())) {
                currentItemSeq = item.seq();
            }
        }
        List<InterviewDtos.Turn> turns = new ArrayList<>();
        int currentHint = 0;
        int currentFollowups = 0;
        for (InterviewTurnRecord turn : turnRecords) {
            Integer planSeq = turn.planItemId() == null ? null : seqByPlanId.get(turn.planItemId());
            turns.add(new InterviewDtos.Turn(
                    turn.id(), turn.seq(), planSeq, turn.role(), turn.turnType(),
                    turn.content(), turn.createdAt(), turn.followupDirection()));
            if (currentItemSeq != null && currentItemSeq.equals(planSeq)) {
                if ("HINT".equals(turn.turnType())) {
                    currentHint++;
                } else if ("FOLLOW_UP".equals(turn.turnType())) {
                    currentFollowups++;
                }
            }
        }
        InterviewBudget budget = readBudget(record.budgetJson());
        InterviewDifficulty difficulty = InterviewDifficulty.parse(record.difficulty());
        return new InterviewDtos.DetailResponse(
                record.id(), record.direction(), record.difficulty(),
                difficulty == null ? record.difficulty() : difficulty.label(),
                record.status(), record.phase(), record.resumeId(), archiveService.resumeName(record),
                budget == null ? plan.size() : budget.mainQuestions(),
                record.createdAt(), record.startedAt(), record.endedAt(), record.elapsedSeconds(),
                record.endReason(), budget, plan,
                new InterviewDtos.Progress(record.mainAsked(),
                        budget == null ? plan.size() : budget.mainQuestions(),
                        record.followupUsed(), record.hintUsed(), currentItemSeq,
                        currentHint, currentFollowups),
                turns, false);
    }

    private Long elapsedOf(InterviewState state, LocalDateTime now) {
        if (state.endedAt != null) {
            return state.elapsedSeconds;
        }
        return state.computeElapsedSeconds(now);
    }

    private InterviewBudget readBudget(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, InterviewBudget.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private InterviewPhase parsePhase(String value) {
        if (value == null) {
            return InterviewPhase.TECHNICAL;
        }
        try {
            return InterviewPhase.valueOf(value);
        } catch (IllegalArgumentException e) {
            return InterviewPhase.TECHNICAL;
        }
    }

    private String normalizeDirection(String raw) {
        if (raw != null) {
            String value = raw.trim();
            if ("JAVA_BACKEND".equalsIgnoreCase(value)
                    || "Java 后端".equals(value) || "Java后端".equals(value)) {
                return "JAVA_BACKEND";
            }
        }
        throw new InterviewValidationException("目前仅支持 Java 后端方向");
    }

    private String normalizeText(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String text) {
        if (text == null) {
            return null;
        }
        String value = text.trim();
        return value.isEmpty() ? null : value;
    }

    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "…";
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException e) {
            throw new IllegalStateException("面试 JSON 序列化失败", e);
        }
    }
}
