package com.deepinterview.report.service;

import com.deepinterview.report.ai.ReportPrompts;
import java.util.List;
import java.util.Locale;

/**
 * 报告内容的服务端硬规则：模型不能靠文字绕过。
 *
 * <p>包括：招聘类结论过滤、维度白名单、评分范围、职业素养证据条数。
 */
public final class ReportContentRules {

    /** 招聘判断类禁用表述：报告不输出录用概率或是否通过。 */
    private static final List<String> FORBIDDEN_PHRASES = List.of(
            "录用概率", "录用率", "是否录用", "建议录用", "不建议录用",
            "是否通过", "能不能通过", "通过率", "passport", "offer");

    private ReportContentRules() {
    }

    /**
     * 文本里是否包含招聘判断类表述。
     */
    public static boolean containsHiringVerdict(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String value = text.toLowerCase(Locale.ROOT);
        for (String phrase : FORBIDDEN_PHRASES) {
            if (value.contains(phrase.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 整体文本（摘要 + 各维度描述 + 改进项）是否包含招聘判断。
     */
    public static boolean containsHiringVerdict(List<String> texts) {
        if (texts == null) {
            return false;
        }
        for (String text : texts) {
            if (containsHiringVerdict(text)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isTechnicalDimension(String dimension) {
        return dimension != null && ReportPrompts.TECHNICAL_DIMENSIONS.contains(dimension.trim());
    }

    public static boolean isSoftSkillDimension(String dimension) {
        return dimension != null && ReportPrompts.SOFT_SKILL_DIMENSIONS.contains(dimension.trim());
    }

    /**
     * 评分是否在 1~5 之间；不在范围内视为无效。
     */
    public static boolean isValidScore(Integer score) {
        return score != null && score >= 1 && score <= 5;
    }
}
