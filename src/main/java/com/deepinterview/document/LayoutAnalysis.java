package com.deepinterview.document;

import java.util.List;

/**
 * 版面分析结果。
 *
 * @param columns     按阅读顺序排列的栏（单栏简历只有一个元素）
 * @param ordered     全局阅读顺序的视觉行
 * @param plainText   适合展示与作为模型输入的纯文本
 * @param columnCount 栏数
 */
public record LayoutAnalysis(
        List<List<DocumentBlock>> columns,
        List<DocumentBlock> ordered,
        String plainText,
        int columnCount) {

    public LayoutAnalysis {
        columns = columns == null ? List.of() : columns.stream().map(List::copyOf).toList();
        ordered = ordered == null ? List.of() : List.copyOf(ordered);
    }
}
