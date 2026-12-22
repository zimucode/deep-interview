package com.deepinterview.report.service;

import com.deepinterview.common.event.InterviewArchivedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 面试归档后自动创建报告任务。
 *
 * <p>报告模块只监听事件，不反向依赖面试模块的内部实现。
 */
@Component
public class ReportArchivedListener {

    private static final Logger log = LoggerFactory.getLogger(ReportArchivedListener.class);

    private final ReportService reportService;

    public ReportArchivedListener(ReportService reportService) {
        this.reportService = reportService;
    }

    @EventListener
    @Transactional
    public void onInterviewArchived(InterviewArchivedEvent event) {
        try {
            reportService.onInterviewArchived(event.userId(), event.sessionId());
            log.info("已创建报告任务 sessionId={}", event.sessionId());
        } catch (RuntimeException e) {
            log.warn("创建报告任务失败 sessionId={}: {}", event.sessionId(), e.getMessage());
        }
    }
}
