package com.deepinterview.report.service;

import com.deepinterview.report.ai.QuestionAnalysisDraft;
import com.deepinterview.report.domain.ReportEvidence;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 证据校验：报告里的每条引用都必须能在候选人自己的回答里找到。
 *
 * <p>规则与服务端面试评估一致：
 * 1. 证据必须指定轮次序号；
 * 2. 引用文本经空白字符归一化后，必须是该轮回答的子串；
 * 3. 轮次必须属于本场面试的候选人回答，且在该轮所属题目范围内。
 */
public final class ReportEvidenceValidator {

    private ReportEvidenceValidator() {
    }

    /**
     * 过滤出有效证据。
     *
     * @param drafts        模型给出的证据草稿
     * @param candidateTurns 本场面试「候选人回答」轮次：轮次序号 → 原文
     * @param allowedSeqs   允许引用的轮次序号（逐题分析时限定在该题；汇总时为全场）
     */
    public static List<ReportEvidence> filterValid(List<QuestionAnalysisDraft.EvidenceDraft> drafts,
                                                    Map<Integer, String> candidateTurns,
                                                    java.util.Set<Integer> allowedSeqs) {
        List<ReportEvidence> result = new ArrayList<>();
        if (drafts == null) {
            return result;
        }
        for (QuestionAnalysisDraft.EvidenceDraft draft : drafts) {
            if (draft == null || draft.turnSeq() == null || draft.quote() == null
                    || draft.quote().isBlank()) {
                continue;
            }
            Integer seq = draft.turnSeq();
            if (allowedSeqs != null && !allowedSeqs.contains(seq)) {
                continue;
            }
            String content = candidateTurns.get(seq);
            if (content == null) {
                continue;
            }
            if (!containsQuote(content, draft.quote())) {
                continue;
            }
            result.add(new ReportEvidence(seq, draft.quote().trim()));
        }
        return result;
    }

    /**
     * 引用是否确实出现在候选人原话里（空白字符归一化后做子串匹配）。
     */
    public static boolean containsQuote(String content, String quote) {
        if (content == null || quote == null) {
            return false;
        }
        String normalizedQuote = normalize(quote);
        if (normalizedQuote.isEmpty()) {
            return false;
        }
        return normalize(content).contains(normalizedQuote);
    }

    /**
     * 统计来自不同轮次的有效证据数量：职业素养维度至少要两条不同轮次的证据。
     */
    public static int distinctTurnCount(List<ReportEvidence> evidence) {
        Map<Integer, Boolean> seen = new LinkedHashMap<>();
        if (evidence != null) {
            for (ReportEvidence item : evidence) {
                if (item != null && item.turnSeq() != null) {
                    seen.put(item.turnSeq(), Boolean.TRUE);
                }
            }
        }
        return seen.size();
    }

    private static String normalize(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
}
