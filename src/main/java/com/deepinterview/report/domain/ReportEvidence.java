package com.deepinterview.report.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 报告正文中的证据引用：指向某一场面试里候选人自己的某条回答。
 *
 * @param turnSeq 面试轮次序号（对应 interview_turn.seq）
 * @param quote   候选人原话片段
 */
public record ReportEvidence(Integer turnSeq, String quote) {

    public ReportEvidence {
        if (turnSeq == null) {
            throw new IllegalArgumentException("证据必须指定轮次序号");
        }
        if (quote == null || quote.isBlank()) {
            throw new IllegalArgumentException("证据必须包含原文引用");
        }
    }

    public static List<ReportEvidence> emptyList() {
        return new ArrayList<>();
    }
}
