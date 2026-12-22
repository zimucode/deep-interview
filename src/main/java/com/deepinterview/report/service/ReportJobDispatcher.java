package com.deepinterview.report.service;

import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 报告生成任务的异步派发。
 *
 * <p>模型调用耗时较长，放在独立线程池里执行，避免拖慢面试结束接口。
 * 任务本身在 MySQL 里，进程重启后仍可被补偿扫描重新领取。
 */
@Service
public class ReportJobDispatcher {

    private static final Logger log = LoggerFactory.getLogger(ReportJobDispatcher.class);

    private final Executor reportExecutor;
    private final ReportJobRunner runner;

    public ReportJobDispatcher(@Qualifier("reportExecutor") Executor reportExecutor,
                               ReportJobRunner runner) {
        this.reportExecutor = reportExecutor;
        this.runner = runner;
    }

    public void dispatch(Long sessionId) {
        try {
            reportExecutor.execute(() -> {
                try {
                    runner.run(sessionId);
                } catch (RuntimeException e) {
                    log.warn("报告任务执行异常 sessionId={}: {}", sessionId, e.getMessage());
                }
            });
        } catch (RuntimeException e) {
            log.warn("报告任务派发失败 sessionId={}: {}", sessionId, e.getMessage());
        }
    }
}
