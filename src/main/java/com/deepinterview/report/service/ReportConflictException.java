package com.deepinterview.report.service;

/**
 * 报告当前状态不允许该操作（返回 409）。
 */
public class ReportConflictException extends RuntimeException {

    public ReportConflictException(String message) {
        super(message);
    }
}
