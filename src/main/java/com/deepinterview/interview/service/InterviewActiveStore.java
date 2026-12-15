package com.deepinterview.interview.service;

import com.deepinterview.interview.domain.InterviewState;
import java.util.List;

/**
 * 面试活动态存储。生产使用 Redis，测试使用内存实现。
 */
public interface InterviewActiveStore {

    InterviewState get(Long sessionId);

    void save(InterviewState state);

    void delete(Long sessionId, Long userId);

    List<InterviewState> listByUser(Long userId);

    /**
     * 分配 sessionId（归档时作为 interview_session.id）。
     */
    long nextSessionId();
}
