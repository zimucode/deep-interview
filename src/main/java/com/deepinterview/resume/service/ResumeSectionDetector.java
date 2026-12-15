package com.deepinterview.resume.service;

import com.deepinterview.document.BlockKind;
import com.deepinterview.document.DocumentBlock;
import com.deepinterview.document.LayoutAnalysis;
import com.deepinterview.resume.domain.ResumeSection;
import com.deepinterview.resume.domain.SectionCategory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 章节切分：把版面切成「章节 + 内容」。
 *
 * <p>两条规则：
 * <ol>
 *   <li><b>版面规则</b>：字号明显更大或整体加粗的短行视为标题（视觉边界）；</li>
 *   <li><b>词典规则</b>：标题文本命中简历常见章节词时也视为标题（语义边界）。</li>
 * </ol>
 *
 * <p>词典只做「章节名 → 类别」的映射，不做内容抽取，因此不需要模型参与。
 */
@Component
public class ResumeSectionDetector {

    /**
     * 强匹配词：命中即视为该类别（按顺序匹配，先具体后笼统）。
     */
    private static final Map<String, SectionCategory> STRONG_PATTERNS = new LinkedHashMap<>();

    /**
     * 弱匹配词：标题文本完全等于它时才生效。
     */
    private static final Map<String, SectionCategory> WEAK_PATTERNS = new LinkedHashMap<>();

    /**
     * 章节内部的子标题（加粗的短行）：不是真正的章节边界，不能把所在章节切开。
     */
    private static final java.util.Set<String> SUB_LABELS = java.util.Set.of(
            "个人职责", "工作职责", "项目职责", "主要职责", "负责内容",
            "项目难点", "项目亮点", "项目介绍", "项目背景", "技术选型",
            "技术栈", "个人贡献", "我的职责", "核心工作", "亮点");

    static {
        put(STRONG_PATTERNS, SectionCategory.EDUCATION, "教育背景", "教育经历", "学历信息", "educational background");
        put(STRONG_PATTERNS, SectionCategory.INTERNSHIP, "实习经历", "实习经验", "实习情况",
                "internship experience", "internships");
        put(STRONG_PATTERNS, SectionCategory.WORK, "工作经历", "工作经验", "职业经历", "工作履历",
                "work experience", "professional experience", "employment");
        put(STRONG_PATTERNS, SectionCategory.PROJECT, "项目经历", "项目经验", "主要项目", "项目实践", "代表项目",
                "project experience", "projects");
        put(STRONG_PATTERNS, SectionCategory.SKILL, "专业技能", "技能特长", "个人技能", "技术技能", "技术栈",
                "technical skills", "skills");
        put(STRONG_PATTERNS, SectionCategory.SUMMARY, "自我评价", "个人评价", "个人简介", "自我介绍",
                "about me", "summary", "profile");
        put(STRONG_PATTERNS, SectionCategory.AWARD, "获奖情况", "荣誉奖项", "获奖经历", "资格证书", "证书",
                "个人竞赛", "竞赛经历", "获奖", "奖项", "荣誉", "奖学金", "竞赛",
                "awards", "certificates", "certifications", "competitions");
        put(STRONG_PATTERNS, SectionCategory.CONTACT, "联系方式", "基本信息", "个人信息", "contact information");

        put(WEAK_PATTERNS, SectionCategory.EDUCATION, "教育", "学历");
        put(WEAK_PATTERNS, SectionCategory.EDUCATION, "education");
        put(WEAK_PATTERNS, SectionCategory.WORK, "工作");
        put(WEAK_PATTERNS, SectionCategory.WORK, "employment");
        put(WEAK_PATTERNS, SectionCategory.INTERNSHIP, "实习");
        put(WEAK_PATTERNS, SectionCategory.INTERNSHIP, "internship");
        put(WEAK_PATTERNS, SectionCategory.PROJECT, "项目");
        put(WEAK_PATTERNS, SectionCategory.PROJECT, "project");
        put(WEAK_PATTERNS, SectionCategory.SKILL, "技能");
        put(WEAK_PATTERNS, SectionCategory.SKILL, "skill");
        put(WEAK_PATTERNS, SectionCategory.AWARD, "荣誉", "获奖");
        put(WEAK_PATTERNS, SectionCategory.AWARD, "award");
        put(WEAK_PATTERNS, SectionCategory.SUMMARY, "评价");
        put(WEAK_PATTERNS, SectionCategory.SUMMARY, "summary");
        put(WEAK_PATTERNS, SectionCategory.CONTACT, "联系");
        put(WEAK_PATTERNS, SectionCategory.CONTACT, "contact");
    }

    private static void put(Map<String, SectionCategory> map, SectionCategory category, String... patterns) {
        for (String pattern : patterns) {
            map.put(normalize(pattern), category);
        }
    }

    /**
     * 归一化：去掉空白与常见标点，便于宽松匹配。
     */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replaceAll("[\\s\\u3000:：·•\\-—_、,，.。()（）【】\\[\\]]", "").toLowerCase(Locale.ROOT);
    }

    /**
     * 对整份版面做章节切分。
     */
    public List<ResumeSection> detect(LayoutAnalysis layout) {
        // 用已经排好阅读顺序的 ordered（它是按页、按栏排好的），而不是逐栏切分：
        // 否则多页简历的第 2 页会被当成一个新章节，把一个跨页的项目/工作经历截断。
        return detectInColumn(layout.ordered(), 0);
    }

    private List<ResumeSection> detectInColumn(List<DocumentBlock> column, int columnIndex) {
        List<Integer> headingIndexes = new ArrayList<>();
        for (int i = 0; i < column.size(); i++) {
            if (isHeadingCandidate(column.get(i))) {
                headingIndexes.add(i);
            }
        }
        List<ResumeSection> sections = new ArrayList<>();
        if (headingIndexes.isEmpty()) {
            sections.add(new ResumeSection(null, SectionCategory.OTHER, column, columnIndex));
            return sections;
        }
        int start = 0;
        for (int headingIndex : headingIndexes) {
            if (headingIndex > start) {
                // 第一个标题之前的内容单独成段，避免被并入后面的章节。
                List<DocumentBlock> preamble = column.subList(start, headingIndex);
                if (!preamble.isEmpty()) {
                    sections.add(new ResumeSection(null, SectionCategory.OTHER, preamble, columnIndex));
                }
            }
            DocumentBlock headingBlock = column.get(headingIndex);
            int end = headingIndex + 1;
            while (end < column.size() && !isHeadingCandidate(column.get(end))) {
                end++;
            }
            String heading = headingBlock.text();
            sections.add(new ResumeSection(heading, categoryOf(heading),
                    column.subList(headingIndex + 1, end), columnIndex));
            start = end;
        }
        if (start < column.size()) {
            sections.add(new ResumeSection(null, SectionCategory.OTHER, column.subList(start, column.size()), columnIndex));
        }
        return sections;
    }

    /**
     * 是否为章节标题行。
     */
    private boolean isHeadingCandidate(DocumentBlock block) {
        String text = block.text();
        if (text.isEmpty() || text.length() > 40) {
            return false;
        }
        if (SUB_LABELS.contains(normalize(text))) {
            return false;
        }
        if (categoryOf(text) != SectionCategory.OTHER) {
            return true;
        }
        if (block.kind() != BlockKind.HEADING) {
            return false;
        }
        // 版面判定的标题需要足够短，且不能以句读结尾（那多半是一句话被加粗了）。
        return text.length() <= 24 && !text.matches(".*[。；;，,]$");
    }

    /**
     * 根据标题文本判断章节类别。
     */
    public SectionCategory categoryOf(String heading) {
        String normalized = normalize(heading);
        if (normalized.isEmpty()) {
            return SectionCategory.OTHER;
        }
        for (Map.Entry<String, SectionCategory> entry : STRONG_PATTERNS.entrySet()) {
            if (normalized.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        for (Map.Entry<String, SectionCategory> entry : WEAK_PATTERNS.entrySet()) {
            if (normalized.equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        return SectionCategory.OTHER;
    }
}
