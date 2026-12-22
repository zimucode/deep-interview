package com.deepinterview.report.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.deepinterview.report.ai.QuestionAnalysisDraft;
import com.deepinterview.report.domain.ReportEvidence;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 报告证据校验的规则测试。
 */
class ReportEvidenceValidatorTests {

    private final Map<Integer, String> candidateTurns = Map.of(
            2, "我用线程池处理并发请求，通过限流保护下游。",
            5, "这个方案牺牲了一致性，换取吞吐。");

    @Test
    void onlyQuotesFromCandidateTurnsSurvive() {
        List<QuestionAnalysisDraft.EvidenceDraft> drafts = List.of(
                new QuestionAnalysisDraft.EvidenceDraft(2, "我用线程池处理并发请求"),
                new QuestionAnalysisDraft.EvidenceDraft(5, "根本不存在的原话"),
                new QuestionAnalysisDraft.EvidenceDraft(9, "不在本场面试的轮次"),
                new QuestionAnalysisDraft.EvidenceDraft(null, "缺少轮次"),
                new QuestionAnalysisDraft.EvidenceDraft(2, "  "));

        List<ReportEvidence> result = ReportEvidenceValidator.filterValid(
                drafts, candidateTurns, Set.of(2, 5));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).turnSeq()).isEqualTo(2);
        assertThat(result.get(0).quote()).contains("线程池");
    }

    @Test
    void quoteMustBeInsideTheSameTurnAndAllowedQuestion() {
        // 引用的是第 5 轮的原话，但当前题目只允许引用第 2 轮
        List<QuestionAnalysisDraft.EvidenceDraft> drafts = List.of(
                new QuestionAnalysisDraft.EvidenceDraft(5, "牺牲了一致性"));

        List<ReportEvidence> result = ReportEvidenceValidator.filterValid(
                drafts, candidateTurns, Set.of(2));

        assertThat(result).isEmpty();
    }

    @Test
    void quoteMatchesAfterWhitespaceNormalization() {
        assertThat(ReportEvidenceValidator.containsQuote(
                "我用   线程池\n处理并发请求", "线程池 处理并发请求")).isTrue();
        assertThat(ReportEvidenceValidator.containsQuote(
                "我用线程池处理并发请求", "用队列削峰")).isFalse();
    }

    @Test
    void distinctTurnCountCountsDifferentTurnsOnly() {
        List<ReportEvidence> evidence = List.of(
                new ReportEvidence(2, "同一轮的引用"),
                new ReportEvidence(2, "同一轮的引用2"),
                new ReportEvidence(5, "另一轮的引用"));

        assertThat(ReportEvidenceValidator.distinctTurnCount(evidence)).isEqualTo(2);
        assertThat(ReportEvidenceValidator.distinctTurnCount(List.of())).isZero();
    }
}
