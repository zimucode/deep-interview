package com.deepinterview.resume.service;

/**
 * 简历文件超过大小限制。
 */
public class ResumeFileTooLargeException extends RuntimeException {

    public ResumeFileTooLargeException(String message) {
        super(message);
    }
}
