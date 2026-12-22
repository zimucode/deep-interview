package com.deepinterview.common.event;

import java.util.List;

/**
 * 面试归档删除事件（事务提交后派发）：证据已随报告级联删除，据此重算掌握度。
 *
 * @param userId    归属用户
 * @param sessionId 被删除的会话 id
 * @param nodeIds   删除前该会话涉及的知识节点 id
 */
public record InterviewDeletedEvent(Long userId, Long sessionId, List<Long> nodeIds) {
}