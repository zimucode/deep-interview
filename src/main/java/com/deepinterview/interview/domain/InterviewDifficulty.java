package com.deepinterview.interview.domain;

import java.util.Locale;

/**
 * 难度三档，同时决定主问题数与题型配比。
 *
 * <p>外部只显示「校招初级 / 社招中级 / 社招高级」，数字 difficulty 仅用于给计划项定深度。
 */
public enum InterviewDifficulty {

    JUNIOR("校招初级", 2, 8, 4, 3, 1, 0),
    MIDDLE("社招中级", 3, 10, 4, 3, 2, 1),
    SENIOR("社招高级", 4, 12, 3, 4, 3, 2);

    private final String label;
    private final int baseDifficulty;
    private final int questionCount;
    private final int basicCount;
    private final int projectCount;
    private final int scenarioCount;
    private final int concurrencyCount;

    InterviewDifficulty(String label, int baseDifficulty, int questionCount, int basicCount,
                        int projectCount, int scenarioCount, int concurrencyCount) {
        this.label = label;
        this.baseDifficulty = baseDifficulty;
        this.questionCount = questionCount;
        this.basicCount = basicCount;
        this.projectCount = projectCount;
        this.scenarioCount = scenarioCount;
        this.concurrencyCount = concurrencyCount;
    }

    public String label() {
        return label;
    }

    public int baseDifficulty() {
        return baseDifficulty;
    }

    public int questionCount() {
        return questionCount;
    }

    public int basicCount() {
        return basicCount;
    }

    public int projectCount() {
        return projectCount;
    }

    public int scenarioCount() {
        return scenarioCount;
    }

    public int concurrencyCount() {
        return concurrencyCount;
    }

    /**
     * 兼容枚举英文值以及界面中文标签。
     */
    public static InterviewDifficulty parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        for (InterviewDifficulty item : values()) {
            if (item.name().equalsIgnoreCase(value) || item.label.equals(value)) {
                return item;
            }
        }
        return switch (value.toUpperCase(Locale.ROOT)) {
            case "初级", "校招" -> JUNIOR;
            case "中级" -> MIDDLE;
            case "高级" -> SENIOR;
            default -> null;
        };
    }
}
