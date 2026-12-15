package com.deepinterview.document;

/**
 * 文档中的一个视觉行（不是段落，也不是字符）。
 *
 * <p>保留位置与字号等信息，是后续做章节切分与分栏阅读的依据——
 * 这些正是「纯文本」中间表示会丢掉、而结构化最需要的信息。
 *
 * @param text         行文本
 * @param kind         行类型
 * @param fontSize     字号（PDF 为字高，DOCX 为磅值；无法确定时为 0）
 * @param bold         是否加粗
 * @param x            左边距（PDF 为页面坐标，DOCX 恒为 0）
 * @param y            纵向位置，越小越靠上（PDF 为页面坐标，DOCX 用递增序号模拟）
 * @param width        行宽度
 * @param indentLevel  缩进层级，0 表示顶格
 * @param page         页码，从 1 开始（排序时必须先按页码，否则多页的 y 坐标会互相穿插）
 */
public record DocumentBlock(
        String text,
        BlockKind kind,
        float fontSize,
        boolean bold,
        float x,
        float y,
        float width,
        int indentLevel,
        int page) {

    public DocumentBlock {
        text = text == null ? "" : text.strip();
        page = Math.max(page, 1);
    }

    /**
     * 兼容单页场景的构造：页码默认为 1。
     */
    public DocumentBlock(String text, BlockKind kind, float fontSize, boolean bold,
                         float x, float y, float width, int indentLevel) {
        this(text, kind, fontSize, bold, x, y, width, indentLevel, 1);
    }

    public boolean isBlank() {
        return text.isBlank();
    }

    /**
     * 是否可能是章节标题：字号更大、加粗，或整体很短。
     */
    public boolean looksLikeHeading(float bodyFontSize) {
        if (text.isBlank() || text.length() > 40) {
            return false;
        }
        if (bodyFontSize > 0 && fontSize >= bodyFontSize * 1.12f) {
            return true;
        }
        return bold && text.length() <= 24;
    }
}
