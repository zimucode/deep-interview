package com.deepinterview.report.service;

import com.deepinterview.report.mapper.ReportJobRecord;
import com.deepinterview.report.mapper.ReportMapper;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 报告与任务的创建、重置（独立事务，保证「报告 + 任务」要么都建好，要么都不建）。
 */
@Service
public class ReportTaskCreator {

    private static final Logger log = LoggerFactory.getLogger(ReportTaskCreator.class);

    private static final int MAX_ATTEMPT = 3;

    private final ReportMapper reportMapper;

    public ReportTaskCreator(ReportMapper reportMapper) {
        this.reportMapper = reportMapper;
    }

    /**
     * 幂等创建报告与任务。返回 true 表示本次新建。
     */
    @Transactional
    public boolean createIfAbsent(Long userId, Long sessionId) {
        if (reportMapper.findReportBySessionId(sessionId) != null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        reportMapper.insertReport(sessionId, userId, "PENDING", now, now);
        if (reportMapper.findJobBySessionId(sessionId) == null) {
            reportMapper.insertJob(sessionId, "PENDING", MAX_ATTEMPT, now, now, now);
        }
        log.info("已创建报告与任务 sessionId={}", sessionId);
        return true;
    }

    /**
     * 任务缺失但报告已存在时补建任务（例如上一次创建只完成了一半）。
     */
    @Transactional
    public void ensureJob(Long sessionId) {
        if (reportMapper.findJobBySessionId(sessionId) != null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        reportMapper.insertJob(sessionId, "PENDING", MAX_ATTEMPT, now, now, now);
        log.info("已补建报告任务 sessionId={}", sessionId);
    }

    /**
     * 重置任务为待执行状态（手动重试）。
     */
    @Transactional
    public void resetJob(Long sessionId) {
        LocalDateTime now = LocalDateTime.now();
        ReportJobRecord job = reportMapper.findJobBySessionId(sessionId);
        if (job == null) {
            reportMapper.insertJob(sessionId, "PENDING", MAX_ATTEMPT, now, now, now);
        } else {
            reportMapper.updateJob(sessionId, "PENDING", now, null, now);
        }
        reportMapper.updateReportStatus(sessionId, "PENDING", null, now);
    }
}
