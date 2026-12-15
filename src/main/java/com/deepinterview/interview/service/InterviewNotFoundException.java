package com.deepinterview.interview.service;

/**
 * 面试会话不存在或不属于当前用户。
 */
public class InterviewNotFoundException extends RuntimeException {

    public InterviewNotFoundException(String message) {
        super(message);
    }
}
