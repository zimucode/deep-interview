package com.deepinterview.resume.service;

/**
 * 简历版本当前状态不允许该操作（例如 AI 解析进行中时修改或确认）。
 */
public class ResumeConflictException extends RuntimeException {

    public ResumeConflictException(String message) {
        super(message);
    }
}
