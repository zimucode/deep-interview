package com.deepinterview.resume.service;

import com.deepinterview.document.DocumentBlock;
import com.deepinterview.resume.domain.ResumeSection;
import com.deepinterview.resume.domain.ResumeSectionData;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 章节结构的读写与还原。
 */
final class ResumeSections {

    private ResumeSections() {
    }

    /**
     * 把持久化的章节结构还原成可供解析与预填使用的形式。
     */
    static List<ResumeSection> read(String json, ObjectMapper objectMapper) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<ResumeSectionData> data = objectMapper.readValue(json,
                    new tools.jackson.core.type.TypeReference<List<ResumeSectionData>>() {
                    });
            List<ResumeSection> sections = new ArrayList<>();
            for (ResumeSectionData item : data) {
                List<DocumentBlock> blocks = new ArrayList<>();
                for (ResumeSectionData.SectionBlock block : item.blocks()) {
                    blocks.add(new DocumentBlock(block.text(), block.kind(), 0f, false, 0f, 0f, 0f,
                            block.indentLevel()));
                }
                sections.add(new ResumeSection(item.heading(), item.category(), blocks, item.columnIndex()));
            }
            return sections;
        } catch (JacksonException e) {
            return List.of();
        }
    }
}
