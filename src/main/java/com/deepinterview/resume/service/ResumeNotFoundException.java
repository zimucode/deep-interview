package com.deepinterview.resume.service;

/**
 * 简历版本不存在或不属于当前用户。
 */
public class ResumeNotFoundException extends RuntimeException {

    public ResumeNotFoundException(String message) {
        super(message);
    }
}
