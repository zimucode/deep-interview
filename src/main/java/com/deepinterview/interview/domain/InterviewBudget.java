package com.deepinterview.interview.domain;

/**
 * 一场面试的服务端硬预算（不含任何时间上限）。
 */
public record InterviewBudget(
        int mainQuestions,
        int maxFollowupsPerQuestion,
        int maxModelCalls,
        int maxTokens) {
}
