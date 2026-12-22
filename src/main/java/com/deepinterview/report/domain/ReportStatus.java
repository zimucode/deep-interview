package com.deepinterview.report.domain;

/**
 * 报告状态。
 *
 * <p>与面试主状态机相互独立：面试结束（FINISHED）后由报告模块自行推进。
 */
public enum ReportStatus {

    /** 任务已创建，尚未开始生成。 */
    PENDING,

    /** 正在生成。 */
    GENERATING,

    /** 已生成（可能包含“资料有限”的说明）。 */
    SUCCEEDED,

    /** 生成失败，可重试。 */
    FAILED
}
