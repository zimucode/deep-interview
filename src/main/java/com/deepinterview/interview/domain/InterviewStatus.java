package com.deepinterview.interview.domain;

/**
 * 面试会话生命周期状态。
 */
public enum InterviewStatus {
    CREATED,
    PLAN_READY,
    PLAN_FAILED,
    IN_PROGRESS,
    FINISHED,
    ABORTED;

    public boolean terminal() {
        return this == FINISHED || this == ABORTED;
    }
}
