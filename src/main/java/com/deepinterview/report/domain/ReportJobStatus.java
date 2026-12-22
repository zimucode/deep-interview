package com.deepinterview.report.domain;

/**
 * 报告生成任务状态。
 *
 * <p>一场面试只有一条任务；重试复用同一条任务。
 */
public enum ReportJobStatus {

    /** 等待执行。 */
    PENDING,

    /** 已领取，正在生成。 */
    RUNNING,

    /** 全部步骤完成。 */
    SUCCEEDED,

    /** 达到重试上限或出现不可恢复错误，等待用户手动重试。 */
    FAILED
}
