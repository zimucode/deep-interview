package com.deepinterview.resume.service;

/**
 * 简历上传或内容校验失败，消息可直接展示给用户。
 */
public class InvalidResumeException extends RuntimeException {

    public InvalidResumeException(String message) {
        super(message);
    }
}
