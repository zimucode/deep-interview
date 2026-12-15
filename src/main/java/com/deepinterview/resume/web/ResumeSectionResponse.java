package com.deepinterview.resume.web;

import com.deepinterview.resume.domain.SectionCategory;
import java.util.List;

/**
 * 章节信息（返回给前端展示与预填）。
 */
public record ResumeSectionResponse(
        int index,
        String heading,
        SectionCategory category,
        int columnIndex,
        String text,
        List<String> lines) {
}
