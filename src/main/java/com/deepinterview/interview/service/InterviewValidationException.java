package com.deepinterview.interview.service;

/**
 * 面试请求参数或配置不合法。
 */
public class InterviewValidationException extends RuntimeException {

    public InterviewValidationException(String message) {
        super(message);
    }
}
