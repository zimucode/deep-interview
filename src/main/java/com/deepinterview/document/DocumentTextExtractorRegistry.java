package com.deepinterview.document;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 按来源类型分发到具体的提取器。
 */
@Component
public class DocumentTextExtractorRegistry {

    private final Map<SourceType, DocumentTextExtractor> extractors;

    public DocumentTextExtractorRegistry(List<DocumentTextExtractor> extractors) {
        this.extractors = extractors.stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(
                        DocumentTextExtractor::sourceType, extractor -> extractor));
    }

    public DocumentTextExtractor require(SourceType sourceType) {
        DocumentTextExtractor extractor = extractors.get(sourceType);
        if (extractor == null) {
            throw new DocumentExtractionException("暂不支持该文件格式：" + sourceType);
        }
        return extractor;
    }
}
