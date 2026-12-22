package com.deepinterview.report.service;

/**
 * 报告不存在或不属于当前用户（返回 404）。
 */
public class ReportNotFoundException extends RuntimeException {

    public ReportNotFoundException(String message) {
        super(message);
    }
}
