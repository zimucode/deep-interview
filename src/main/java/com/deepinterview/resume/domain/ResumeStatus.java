package com.deepinterview.resume.domain;

/**
 * 简历版本状态。
 *
 * <p>状态流转：
 * <pre>
 *   上传成功 ──► DRAFT ──确认──► READY（可用，仍可直接修改）
 *      │
 *      └──提取失败──► PARSE_FAILED ──手动编辑/重试──► DRAFT
 * </pre>
 * <p>READY 版本也可以直接编辑：保存后内容继续处于可用状态。
 * 对任意状态触发 AI 重新解析都会进入 PARSING，解析完成回到 DRAFT，需要用户再次确认。
 */
public enum ResumeStatus {

    /** AI 解析进行中（第二步启用）。 */
    PARSING,

    /** 已提取原文，等待用户编辑与确认。 */
    DRAFT,

    /** 已确认，可用于面试；用户仍可直接修改，修改后保持可用。 */
    READY,

    /** 文本提取失败，可基于原文手动填写。 */
    PARSE_FAILED;

    /**
     * 是否允许修改名称与结构化内容。只有 AI 解析进行中的版本不允许修改，
     * 已确认的 READY 版本可以直接编辑。
     */
    public boolean editable() {
        return this != PARSING;
    }

    /**
     * 是否可以确认保存。
     */
    public boolean confirmable() {
        return this == DRAFT || this == PARSE_FAILED;
    }
}
