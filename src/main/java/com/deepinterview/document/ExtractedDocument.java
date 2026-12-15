package com.deepinterview.document;

import java.util.List;

/**
 * 提取结果。
 *
 * @param blocks         按文档顺序排列的视觉行
 * @param suspiciousScan 是否疑似扫描件（提取不到文字）
 */
public record ExtractedDocument(List<DocumentBlock> blocks, boolean suspiciousScan) {

    public ExtractedDocument {
        blocks = blocks == null ? List.of() : List.copyOf(blocks);
    }

    public static ExtractedDocument of(List<DocumentBlock> blocks) {
        String text = blocks.stream().map(DocumentBlock::text).reduce((a, b) -> a + "\n" + b).orElse("");
        return new ExtractedDocument(blocks, text.trim().length() < ExtractionRules.MIN_TEXT_LENGTH);
    }
}
