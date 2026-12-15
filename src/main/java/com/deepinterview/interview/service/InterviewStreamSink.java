package com.deepinterview.interview.service;

/**
 * 面试回答 SSE 的事件回调；事件名对应 message / state / done / error。
 */
@FunctionalInterface
public interface InterviewStreamSink {
    void emit(String event, Object data);
}
