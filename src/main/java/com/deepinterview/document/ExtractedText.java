package com.deepinterview.document;

/**
 * 提取结果。
 *
 * @param text            提取出的纯文本，可能为空
 * @param suspiciousScan  是否疑似扫描件（文本几乎为空，通常意味着 PDF 里只有图片）
 */
public record ExtractedText(String text, boolean suspiciousScan) {

    public static ExtractedText of(String text) {
        String normalized = text == null ? "" : text;
        boolean scan = normalized.trim().length() < ExtractionRules.MIN_TEXT_LENGTH;
        return new ExtractedText(normalized, scan);
    }
}
