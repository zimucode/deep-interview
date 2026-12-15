package com.deepinterview.resume.web;

/**
 * 当前用户的简历数量配额。
 */
public record ResumeQuotaResponse(int used, int limit) {
}
