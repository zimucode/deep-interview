package com.deepinterview.document;

/**
 * 文本提取的判定规则。
 */
public final class ExtractionRules {

    /**
     * 提取文本少于该长度时，判定为疑似扫描件或空文档。
     */
    public static final int MIN_TEXT_LENGTH = 50;

    private ExtractionRules() {
    }
}
