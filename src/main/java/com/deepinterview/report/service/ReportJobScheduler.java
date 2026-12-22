package com.deepinterview.report.service;

import com.deepinterview.interview.mapper.InterviewSessionRecord;
import com.deepinterview.interview.service.InterviewArchiveService;
import com.deepinterview.report.mapper.ReportJobRecord;
import com.deepinterview.report.mapper.ReportMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 报告任务补偿扫描：进程重启后继续处理未完成的任务。
 *
 * <p>扫描两类情况：
 * 1. 归档了但还没有报告记录的面试（补建报告与任务）；
 * 2. 停在 PENDING 且已到执行时间的任务（重新派发）。
 *
 * <p>测试环境通过 app.report.scheduler-enabled=false 关闭。
 */
@Component
@ConditionalOnProperty(name = "app.report.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class ReportJobScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReportJobScheduler.class);

    /** 单轮最多补建的报告数量，避免一次扫描做太多模型调用。 */
    private static final int MAX_BACKFILL_PER_ROUND = 3;

    /** 领取任务后超过这个分钟数仍没有进展，视为进程退出遗留，重置为待执行。 */
    private static final int STALE_JOB_MINUTES = 10;

    private final ReportMapper reportMapper;
    private final ReportTaskCreator taskCreator;
    private final InterviewArchiveService archiveService;
    private final ReportJobDispatcher dispatcher;

    public ReportJobScheduler(ReportMapper reportMapper, ReportTaskCreator taskCreator,
                              InterviewArchiveService archiveService, ReportJobDispatcher dispatcher) {
        this.reportMapper = reportMapper;
        this.taskCreator = taskCreator;
        this.archiveService = archiveService;
        this.dispatcher = dispatcher;
    }

    /**
     * 每 30 秒扫描一次。
     */
    @Scheduled(fixedDelayString = "${app.report.scheduler-interval-ms:30000}",
            initialDelayString = "${app.report.scheduler-initial-delay-ms:10000}")
    public void sweep() {
        try {
            backfillMissingReports();
            requeuePendingJobs();
        } catch (RuntimeException e) {
            log.warn("报告任务补偿扫描失败: {}", e.getMessage());
        }
    }

    /**
     * 为「已归档但还没有报告」或「有报告但没有任务」的面试补齐。
     */
    private void backfillMissingReports() {
        List<Long> sessionIds = archiveService.archivedSessionIds();
        int created = 0;
        for (Long sessionId : sessionIds) {
            if (created >= MAX_BACKFILL_PER_ROUND) {
                return;
            }
            boolean hasReport = reportMapper.findReportBySessionId(sessionId) != null;
            boolean hasJob = reportMapper.findJobBySessionId(sessionId) != null;
            if (hasReport && hasJob) {
                continue;
            }
            InterviewSessionRecord session = archiveService.findById(sessionId);
            if (session == null) {
                continue;
            }
            if (!hasReport) {
                taskCreator.createIfAbsent(session.userId(), sessionId);
            } else {
                taskCreator.ensureJob(sessionId);
            }
            dispatcher.dispatch(sessionId);
            created++;
        }
    }

    /**
     * 把到期的 PENDING 任务重新派发（例如上一次执行时进程退出）。
     */
    private void requeuePendingJobs() {
        // 先把领取后长时间没有进展的任务重置为待执行（进程重启遗留的 RUNNING）。
        LocalDateTime now = LocalDateTime.now();
        int reset = reportMapper.resetStaleRunningJobs(now.minusMinutes(STALE_JOB_MINUTES), now);
        if (reset > 0) {
            log.info("重置了 {} 个停滞的报告任务", reset);
        }
        for (ReportJobRecord job : reportMapper.findRequeueableJobs(now)) {
            dispatcher.dispatch(job.sessionId());
        }
    }
}
