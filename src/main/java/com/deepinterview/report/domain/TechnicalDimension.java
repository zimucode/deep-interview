package com.deepinterview.report.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 技术能力维度结论（1~5 分 + 文字描述 + 证据）。
 *
 * @param dimension   维度名：技术正确性 / 深度与取舍 / 问题分析 / 项目真实性与个人贡献
 * @param score       1~5 分；证据不足时为 null（前端显示“暂无法判断”）
 * @param description 该维度的文字描述
 * @param evidence    支撑该结论的证据
 */
public record TechnicalDimension(
        String dimension,
        Integer score,
        String description,
        List<ReportEvidence> evidence) {

    public TechnicalDimension {
        evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
    }
}
