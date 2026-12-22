package com.deepinterview.report.domain;

/**
 * 优先改进项：最多三条，每条包含可执行的练习建议。
 *
 * @param title      问题标题
 * @param suggestion 可执行的练习建议
 */
public record Improvement(String title, String suggestion) {
}
