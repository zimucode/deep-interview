package com.deepinterview.common.event;

/**
 * 报告生成成功事件（事务提交后派发）：触发知识证据与掌握度聚合。
 *
 * @param userId    归属用户
 * @param sessionId 面试会话 id
 * @param reportId  报告 id
 */
public record ReportGeneratedEvent(Long userId, Long sessionId, Long reportId) {
}