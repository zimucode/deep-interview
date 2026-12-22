package com.deepinterview.common.event;

/**
 * 面试归档完成事件：面试结束并写入 MySQL 归档后发布。
 *
 * <p>报告模块监听该事件后创建报告任务。事件放在 common 包里，
 * 避免 interview 与 report 两个模块互相依赖。
 */
public record InterviewArchivedEvent(Long userId, Long sessionId) {
}
