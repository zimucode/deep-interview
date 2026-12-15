package com.deepinterview.resume.domain;

import com.deepinterview.document.DocumentBlock;
import java.util.List;

/**
 * 简历章节。
 *
 * @param heading     原始标题文本；文档开头没有标题时为 null
 * @param category    标题识别出的类别
 * @param blocks      章节内容（已按阅读顺序）
 * @param columnIndex 所在栏序号
 */
public record ResumeSection(
        String heading,
        SectionCategory category,
        List<DocumentBlock> blocks,
        int columnIndex) {

    public ResumeSection {
        blocks = blocks == null ? List.of() : List.copyOf(blocks);
    }

    public String text() {
        return blocks.stream().map(DocumentBlock::text)
                .reduce((a, b) -> a + "\n" + b).orElse("");
    }
}
