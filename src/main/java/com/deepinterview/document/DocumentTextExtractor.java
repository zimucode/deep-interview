package com.deepinterview.document;

import java.util.List;

/**
 * 文档文本提取器：把 PDF / DOCX 转成带布局信息的视觉行序列。
 *
 * <p>每个实现只负责一种格式，由 {@link DocumentTextExtractorRegistry} 按类型分发。
 * 实现必须尽量保留版面信息（字号、加粗、位置、缩进），因为
 * 简历的语义边界几乎就等于视觉边界。
 */
public interface DocumentTextExtractor {

    /**
     * 该实现支持的来源类型。
     */
    SourceType sourceType();

    /**
     * 提取视觉行。失败时抛出 {@link DocumentExtractionException}。
     */
    ExtractedDocument extract(byte[] content);
}
