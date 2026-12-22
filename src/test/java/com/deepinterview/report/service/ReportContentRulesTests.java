package com.deepinterview.report.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 报告内容的服务端硬规则测试。
 */
class ReportContentRulesTests {

    @Test
    void hiringVerdictIsRejected() {
        assertThat(ReportContentRules.containsHiringVerdict("候选人录用概率较高")).isTrue();
        assertThat(ReportContentRules.containsHiringVerdict("建议录用")).isTrue();
        assertThat(ReportContentRules.containsHiringVerdict("这场面试的表现不错")).isFalse();
        assertThat(ReportContentRules.containsHiringVerdict((String) null)).isFalse();
    }

    @Test
    void onlyKnownDimensionsAreAccepted() {
        assertThat(ReportContentRules.isTechnicalDimension("技术正确性")).isTrue();
        assertThat(ReportContentRules.isTechnicalDimension("深度与取舍")).isTrue();
        assertThat(ReportContentRules.isTechnicalDimension("问题分析")).isTrue();
        assertThat(ReportContentRules.isTechnicalDimension("项目真实性与个人贡献")).isTrue();
        assertThat(ReportContentRules.isTechnicalDimension("代码风格")).isFalse();

        assertThat(ReportContentRules.isSoftSkillDimension("倾听与澄清")).isTrue();
        assertThat(ReportContentRules.isSoftSkillDimension("压力下表现")).isTrue();
        assertThat(ReportContentRules.isSoftSkillDimension("技术正确性")).isFalse();
    }

    @Test
    void scoreMustBeWithinOneToFive() {
        assertThat(ReportContentRules.isValidScore(1)).isTrue();
        assertThat(ReportContentRules.isValidScore(5)).isTrue();
        assertThat(ReportContentRules.isValidScore(0)).isFalse();
        assertThat(ReportContentRules.isValidScore(6)).isFalse();
        assertThat(ReportContentRules.isValidScore(null)).isFalse();
    }
}
