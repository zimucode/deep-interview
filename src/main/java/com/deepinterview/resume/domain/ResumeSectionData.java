package com.deepinterview.resume.domain;

import com.deepinterview.document.BlockKind;
import java.util.List;

/**
 * 章节的持久化形式（存放在 resume.sections_json）。
 *
 * <p>保存识别出的章节与内容块，便于后续的预填、AI 解析与页面展示，
 * 避免每次都重新解析原始文件。
 */
public record ResumeSectionData(
        String heading,
        SectionCategory category,
        int columnIndex,
        List<SectionBlock> blocks) {

    public ResumeSectionData {
        blocks = blocks == null ? List.of() : List.copyOf(blocks);
    }

    /**
     * 章节内容块（只保留与结构化相关的字段）。
     */
    public record SectionBlock(String text, BlockKind kind, int indentLevel) {

        public SectionBlock {
            text = text == null ? "" : text;
            kind = kind == null ? BlockKind.BODY : kind;
        }
    }
}
