package com.deepinterview.report.service;

import com.deepinterview.ai.service.AiClientRouter;
import com.deepinterview.interview.mapper.InterviewSessionRecord;
import com.deepinterview.interview.service.InterviewArchiveService;
import com.deepinterview.report.mapper.ReportMapper;
import com.deepinterview.report.mapper.ReportRecord;
import com.deepinterview.report.web.ReportDtos;
import com.deepinterview.review.service.KnowledgeAssessmentService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

/**
 * 报告业务：创建任务、查询历史与详情、失败重试。
 *
 * <p>报告只读取已归档的面试数据，不修改面试轮次、评分与结束原因。
 */
@Service
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    private final ReportMapper reportMapper;
    private final InterviewArchiveService archiveService;
    private final ReportJobDispatcher dispatcher;
    private final ObjectMapper objectMapper;
    private final ReportTaskCreator taskCreator;
    private final AiClientRouter aiClientRouter;
    private final KnowledgeAssessmentService knowledgeAssessmentService;

    public ReportService(ReportMapper reportMapper, InterviewArchiveService archiveService,
                         ReportJobDispatcher dispatcher, ObjectMapper objectMapper,
                         ReportTaskCreator taskCreator, AiClientRouter aiClientRouter,
                         KnowledgeAssessmentService knowledgeAssessmentService) {
        this.reportMapper = reportMapper;
        this.archiveService = archiveService;
        this.dispatcher = dispatcher;
        this.objectMapper = objectMapper;
        this.taskCreator = taskCreator;
        this.aiClientRouter = aiClientRouter;
        this.knowledgeAssessmentService = knowledgeAssessmentService;
    }

    /**
     * 面试归档后创建报告与任务；重复调用幂等。
     */
    @Transactional
    public void onInterviewArchived(Long userId, Long sessionId) {
        if (taskCreator.createIfAbsent(userId, sessionId)) {
            dispatchAfterCommit(sessionId);
        }
    }

    /**
     * 历史报告列表：本人所有已结束的面试，附带报告状态。
     */
    public List<ReportDtos.SummaryResponse> list(Long userId) {
        Map<Long, ReportRecord> reports = new LinkedHashMap<>();
        for (ReportRecord record : reportMapper.listReportsByUserId(userId)) {
            reports.put(record.sessionId(), record);
        }
        List<ReportDtos.SummaryResponse> result = new ArrayList<>();
        for (InterviewSessionRecord session : archiveService.list(userId)) {
            ReportRecord report = reports.get(session.id());
            result.add(new ReportDtos.SummaryResponse(
                    session.id(),
                    session.direction(),
                    session.difficulty(),
                    archiveService.resumeName(session),
                    session.startedAt(),
                    session.endedAt(),
                    session.elapsedSeconds(),
                    session.endReason(),
                    report == null ? null : report.status(),
                    report == null ? null : report.completenessNote(),
                    report == null ? null : report.generatedAt(),
                    report != null && "FAILED".equals(report.status())));
        }
        return result;
    }

    /**
     * 报告详情。面试不存在或不属于本人时返回 404。
     */
    public ReportDtos.DetailResponse get(Long userId, Long sessionId) {
        InterviewSessionRecord session = archiveService.find(userId, sessionId);
        if (session == null) {
            throw new ReportNotFoundException("面试记录不存在或已被删除");
        }
        ReportRecord report = reportMapper.findReportBySessionIdAndUserId(sessionId, userId);
        if (report == null) {
            // 归档早于报告功能发布的面试：此时补建任务，保证用户能看到真实状态。
            aiClientRouter.requireConfigured(userId);
            createReportTask(userId, sessionId);
            report = reportMapper.findReportBySessionIdAndUserId(sessionId, userId);
        }
        return toDetail(session, report);
    }

    /**
     * 失败后手动重试：同一场面试复用同一条任务，不产生第二份报告。
     */
    public ReportDtos.DetailResponse retry(Long userId, Long sessionId) {
        InterviewSessionRecord session = archiveService.find(userId, sessionId);
        if (session == null) {
            throw new ReportNotFoundException("面试记录不存在或已被删除");
        }
        ReportRecord report = reportMapper.findReportBySessionIdAndUserId(sessionId, userId);
        if (report == null) {
            aiClientRouter.requireConfigured(userId);
            createReportTask(userId, sessionId);
            return get(userId, sessionId);
        }
        if ("SUCCEEDED".equals(report.status())) {
            throw new ReportConflictException("报告已生成，无需重试");
        }
        aiClientRouter.requireConfigured(userId);
        resetJob(sessionId);
        dispatchAfterCommit(sessionId);
        return get(userId, sessionId);
    }

    /**
     * 补建任务并派发（供「查看详情时发现还没有报告」与后台补偿扫描使用）。
     */
    public void createReportTask(Long userId, Long sessionId) {
        if (taskCreator.createIfAbsent(userId, sessionId)) {
            dispatchAfterCommit(sessionId);
        }
    }

    /**
     * 重置任务为待执行状态（手动重试）。
     */
    public void resetJob(Long sessionId) {
        taskCreator.resetJob(sessionId);
    }

    private ReportDtos.DetailResponse toDetail(InterviewSessionRecord session, ReportRecord report) {
        String status = report == null ? "PENDING" : report.status();
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("summary", report == null ? null : report.summary());
        content.put("technical", report == null ? List.of() : parseJsonArray(report.technicalJson()));
        content.put("softSkills", report == null ? List.of() : parseJsonArray(report.softSkillJson()));
        content.put("perQuestion", report == null ? List.of() : parseJsonArray(report.perQuestionJson()));
        content.put("improvements", report == null ? List.of() : parseJsonArray(report.improvementsJson()));
        return new ReportDtos.DetailResponse(
                session.id(),
                session.direction(),
                session.difficulty(),
                archiveService.resumeName(session),
                session.startedAt(),
                session.endedAt(),
                session.elapsedSeconds(),
                session.endReason(),
                status,
                report == null ? null : report.errorMessage(),
                report == null ? null : report.completenessNote(),
                report == null ? null : report.generatedAt(),
                report == null ? null : report.modelName(),
                report == null ? null : report.promptVersion(),
                content,
                knowledgeAssessmentService.listForSession(session.id()));
    }

    private List<Object> parseJsonArray(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, List.class);
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /**
     * 事务提交后再派发任务，避免执行线程读不到尚未提交的报告记录。
     */
    private void dispatchAfterCommit(Long sessionId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatcher.dispatch(sessionId);
                }
            });
        } else {
            dispatcher.dispatch(sessionId);
        }
    }
}
