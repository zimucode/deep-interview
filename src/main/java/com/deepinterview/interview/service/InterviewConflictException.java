package com.deepinterview.interview.service;

/**
 * 面试会话当前状态不允许该操作（例如 PLAN_READY 之外 start、并发处理中等）。
 */
public class InterviewConflictException extends RuntimeException {

    public InterviewConflictException(String message) {
        super(message);
    }
}
