package com.deepinterview.report.service;

import com.deepinterview.common.event.ReportGeneratedEvent;
import com.deepinterview.interview.mapper.InterviewPlanItemRecord;
import com.deepinterview.interview.mapper.InterviewSessionRecord;
import com.deepinterview.interview.mapper.InterviewTurnRecord;
import com.deepinterview.interview.mapper.TurnEvaluationRecord;
import com.deepinterview.interview.service.InterviewArchiveService;
import com.deepinterview.report.domain.AggregatedQuestion;
import com.deepinterview.report.domain.PerQuestionAnalysis;
import com.deepinterview.report.domain.ReportContent;
import com.deepinterview.report.mapper.ReportJobRecord;
import com.deepinterview.report.mapper.ReportJobStepRecord;
import com.deepinterview.report.mapper.ReportMapper;
import com.deepinterview.report.mapper.ReportRecord;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 报告生成任务的执行器：逐题分析 → 汇总 → 落库。
 *
 * <p>以「步骤」为单位推进：单题失败不影响其他题，汇总失败也不会抹掉已完成的逐题结果。
 * report 表的 JSON 列存放通过服务端校验后的结构化结果，模型原始输出不入库。
 */
@Service
public class ReportJobRunner {

    private static final Logger log = LoggerFactory.getLogger(ReportJobRunner.class);

    private static final String SUMMARY_STEP = "summary";

    private static final String QUESTION_BATCH_STEP = "question-batch";

    private static final String EVAL_V2 = "interview.eval.v2";

    private final ReportMapper reportMapper;
    private final ReportGenerator generator;
    private final ObjectMapper objectMapper;
    private final InterviewArchiveService archiveService;
    private final EvaluationAggregator aggregator;
    private final ApplicationEventPublisher eventPublisher;

    public ReportJobRunner(ReportMapper reportMapper, ReportGenerator generator,
                           ObjectMapper objectMapper, InterviewArchiveService archiveService,
                           EvaluationAggregator aggregator, ApplicationEventPublisher eventPublisher) {
        this.reportMapper = reportMapper;
        this.generator = generator;
        this.objectMapper = objectMapper;
        this.archiveService = archiveService;
        this.aggregator = aggregator;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 执行一场面试的报告生成。
     *
     * @param sessionId 会话 id
     */
    public void run(Long sessionId) {
        ReportJobRecord job = reportMapper.findJobBySessionId(sessionId);
        if (job == null) {
            log.warn("报告任务不存在，跳过: sessionId={}", sessionId);
            return;
        }
        if (reportMapper.claimJob(sessionId, LocalDateTime.now(), instanceId()) == 0) {
            log.info("报告任务已被领取或不在待执行状态，跳过: sessionId={}", sessionId);
            return;
        }
        if (reportMapper.findReportBySessionId(sessionId) == null) {
            log.warn("报告记录不存在，跳过: sessionId={}", sessionId);
            return;
        }
        reportMapper.updateReportStatus(sessionId, "GENERATING", null, LocalDateTime.now());

        InterviewSessionRecord session = archiveService.findById(sessionId);
        if (session == null) {
            failJob(sessionId, "面试会话不存在");
            return;
        }
        List<InterviewPlanItemRecord> planItems = archiveService.planItems(sessionId);
        List<InterviewTurnRecord> turns = archiveService.turns(sessionId);
        Map<Integer, String> candidateTurns = ReportGenerator.candidateAnswers(turns);
        Map<Long, List<String>> corePoints = ReportGenerator.corePointsOf(planItems, objectMapper);
        List<ReportSourceView.QuestionView> questions =
                ReportSourceView.buildQuestions(planItems, turns, corePoints);

        // 评估全部为 v2 时走聚合路径（评估即证据，不再逐题重读对话）；否则回退旧逐题路径。
        List<TurnEvaluationRecord> evaluations = archiveService.evaluations(sessionId);
        boolean useAggregation = !evaluations.isEmpty()
                && evaluations.stream().allMatch(e -> EVAL_V2.equals(e.schemaVersion()));
        if (useAggregation) {
            runAggregated(sessionId, session, planItems, turns, evaluations, corePoints, questions);
            return;
        }

        List<PerQuestionAnalysis> analyses = new ArrayList<>();
        List<String> failedQuestions = new ArrayList<>();
        for (ReportSourceView.QuestionView question : questions) {
            if (!question.answered()) {
                continue;
            }
            String stepKey = "question:" + question.seq();
            PerQuestionAnalysis cached = readQuestionStep(sessionId, stepKey);
            if (cached != null) {
                analyses.add(cached);
                continue;
            }
            try {
                PerQuestionAnalysis analysis = generator.analyzeQuestion(session.userId(), sessionId, question);
                if (analysis == null) {
                    throw new IllegalStateException("逐题分析没有产出");
                }
                analyses.add(analysis);
                writeStep(sessionId, stepKey, "SUCCEEDED", writeJson(analysis), null);
            } catch (RuntimeException e) {
                log.warn("逐题分析失败 sessionId={} seq={}: {}", sessionId, question.seq(), e.getMessage());
                failedQuestions.add("第 " + question.seq() + " 题");
                writeStep(sessionId, stepKey, "FAILED", null, e.getMessage());
            }
            // 每完成一题就落一次部分结果，中途失败也不会丢已完成内容。
            savePartial(sessionId, analyses, failedQuestions);
        }

        if (analyses.isEmpty()) {
            failJob(sessionId, "本场面试没有可用于分析的回答");
            return;
        }

        String completenessNote = completenessNote(session, questions, analyses, failedQuestions);
        try {
            ReportContent content = generator.summarize(session.userId(), sessionId, session,
                    analyses, candidateTurns, completenessNote);
            writeStep(sessionId, SUMMARY_STEP, "SUCCEEDED", writeJson(content), null);
            saveReport(sessionId, content);
            reportMapper.updateJob(sessionId, "SUCCEEDED", LocalDateTime.now(), null, LocalDateTime.now());
            publishReportGenerated(session);
        } catch (RuntimeException e) {
            log.warn("报告汇总失败 sessionId={}: {}", sessionId, e.getMessage());
            writeStep(sessionId, SUMMARY_STEP, "FAILED", null, e.getMessage());
            failJob(sessionId, e.getMessage());
        }
    }

    /**
     * 聚合路径：聚合评估事实 → 批量表达（1 次模型，失败重试 1 次）→ 汇总（1 次模型）。
     */
    private void runAggregated(Long sessionId, InterviewSessionRecord session,
                               List<InterviewPlanItemRecord> planItems, List<InterviewTurnRecord> turns,
                               List<TurnEvaluationRecord> evaluations, Map<Long, List<String>> corePoints,
                               List<ReportSourceView.QuestionView> questions) {
        List<AggregatedQuestion> aggregated = aggregator.aggregate(planItems, turns, evaluations, corePoints);
        List<AggregatedQuestion> answered = new ArrayList<>();
        for (AggregatedQuestion question : aggregated) {
            if (question.answered()) {
                answered.add(question);
            }
        }
        if (answered.isEmpty()) {
            failJob(sessionId, "本场面试没有可用于分析的回答");
            return;
        }

        List<PerQuestionAnalysis> analyses = readBatchStep(sessionId);
        if (analyses == null) {
            try {
                analyses = generator.analyzeQuestionsBatch(session.userId(), sessionId, answered);
            } catch (RuntimeException first) {
                log.warn("批量表达失败，重试一次 sessionId={}: {}", sessionId, first.getMessage());
                try {
                    analyses = generator.analyzeQuestionsBatch(session.userId(), sessionId, answered);
                } catch (RuntimeException second) {
                    writeStep(sessionId, QUESTION_BATCH_STEP, "FAILED", null, second.getMessage());
                    failJob(sessionId, second.getMessage());
                    return;
                }
            }
            writeStep(sessionId, QUESTION_BATCH_STEP, "SUCCEEDED", writeJson(analyses), null);
        }
        savePartial(sessionId, analyses, List.of());

        String completenessNote = completenessNote(session, questions, analyses, List.of());
        try {
            ReportContent content = generator.summarize(session.userId(), sessionId, session,
                    analyses, ReportGenerator.candidateAnswers(turns), completenessNote);
            writeStep(sessionId, SUMMARY_STEP, "SUCCEEDED", writeJson(content), null);
            saveReport(sessionId, content);
            reportMapper.updateJob(sessionId, "SUCCEEDED", LocalDateTime.now(), null, LocalDateTime.now());
            publishReportGenerated(session);
        } catch (RuntimeException e) {
            log.warn("报告汇总失败 sessionId={}: {}", sessionId, e.getMessage());
            writeStep(sessionId, SUMMARY_STEP, "FAILED", null, e.getMessage());
            failJob(sessionId, e.getMessage());
        }
    }

    /** 报告成功后派发掌握度聚合事件；有事务时等提交后再发。 */
    private void publishReportGenerated(InterviewSessionRecord session) {
        ReportRecord report = reportMapper.findReportBySessionId(session.id());
        ReportGeneratedEvent event = new ReportGeneratedEvent(session.userId(), session.id(),
                report == null ? null : report.id());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eventPublisher.publishEvent(event);
                }
            });
        } else {
            eventPublisher.publishEvent(event);
        }
    }

    private List<PerQuestionAnalysis> readBatchStep(Long sessionId) {
        ReportJobStepRecord step = reportMapper.findStep(sessionId, QUESTION_BATCH_STEP);
        if (step == null || !"SUCCEEDED".equals(step.status()) || step.resultJson() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(step.resultJson(),
                    new TypeReference<List<PerQuestionAnalysis>>() {
                    });
        } catch (RuntimeException e) {
            log.debug("读取批量表达步骤失败 sessionId={}: {}", sessionId, e.getMessage());
            return null;
        }
    }

    private void savePartial(Long sessionId, List<PerQuestionAnalysis> analyses,
                             List<String> failedQuestions) {
        String completeness = failedQuestions.isEmpty()
                ? "已完成 " + analyses.size() + " 题的分析，报告仍在生成。"
                : "已完成 " + analyses.size() + " 题的分析；" + String.join("、", failedQuestions)
                + " 分析失败，报告仍在生成。";
        reportMapper.updateReportProgress(sessionId, "GENERATING", writeJson(analyses),
                completeness, LocalDateTime.now());
    }

    private void saveReport(Long sessionId, ReportContent content) {
        reportMapper.updateReportContent(sessionId, "SUCCEEDED", content.summary(),
                writeJson(content.technical()), writeJson(content.softSkills()),
                writeJson(content.perQuestion()), writeJson(content.improvements()),
                content.completenessNote(), content.modelName(), content.promptVersion(),
                null, LocalDateTime.now(), LocalDateTime.now());
    }

    private void failJob(Long sessionId, String message) {
        String text = message == null ? "报告生成失败" : message;
        reportMapper.updateReportStatus(sessionId, "FAILED", text, LocalDateTime.now());
        reportMapper.updateJob(sessionId, "FAILED", LocalDateTime.now(), text, LocalDateTime.now());
    }

    /**
     * 完整性说明：由服务端根据真实完成情况生成，不采信模型说法。
     */
    private String completenessNote(InterviewSessionRecord session,
                                    List<ReportSourceView.QuestionView> questions,
                                    List<PerQuestionAnalysis> analyses,
                                    List<String> failedQuestions) {
        int planned = questions.size();
        int answered = 0;
        for (ReportSourceView.QuestionView question : questions) {
            if (question.answered()) {
                answered++;
            }
        }
        StringBuilder note = new StringBuilder();
        note.append("计划 ").append(planned).append(" 题，实际作答 ").append(answered)
                .append(" 题，完成分析 ").append(analyses.size()).append(" 题。");
        if ("USER_ENDED".equals(session.endReason())) {
            note.append("本次面试由你主动结束，评估范围以已作答部分为准。");
        } else if ("CONDUCT_END".equals(session.endReason())) {
            note.append("本次面试因极端行为提前结束，评估不完整。");
        } else if ("ERROR".equals(session.endReason())) {
            note.append("本次面试因异常提前结束，评估不完整。");
        }
        if (!failedQuestions.isEmpty()) {
            note.append(String.join("、", failedQuestions)).append(" 的分析未通过校验，未纳入结论。");
        }
        return note.toString();
    }

    private PerQuestionAnalysis readQuestionStep(Long sessionId, String stepKey) {
        ReportJobStepRecord step = reportMapper.findStep(sessionId, stepKey);
        if (step == null || !"SUCCEEDED".equals(step.status()) || step.resultJson() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(step.resultJson(), PerQuestionAnalysis.class);
        } catch (RuntimeException e) {
            log.debug("读取报告步骤失败 sessionId={} step={}: {}", sessionId, stepKey, e.getMessage());
            return null;
        }
    }

    private void writeStep(Long sessionId, String stepKey, String status, String resultJson, String error) {
        if (reportMapper.findStep(sessionId, stepKey) == null) {
            reportMapper.insertStep(sessionId, stepKey, status, resultJson, error,
                    LocalDateTime.now(), LocalDateTime.now());
        } else {
            reportMapper.updateStep(sessionId, stepKey, status, resultJson, error, LocalDateTime.now());
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException e) {
            throw new IllegalStateException("报告 JSON 序列化失败", e);
        }
    }

    private String instanceId() {
        return "report-" + java.util.UUID.randomUUID();
    }
}
