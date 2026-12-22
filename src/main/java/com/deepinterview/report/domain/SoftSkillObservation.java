package com.deepinterview.report.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 沟通与职业素养维度的观察结论。
 *
 * <p>只描述对话中出现的具体行为，不推断人格；证据不足时前端显示“证据不足，暂无法判断”。
 *
 * @param dimension  维度名：倾听与澄清 / 表达条理 / 诚信与开放 / 尊重与协作 / 压力下表现
 * @param observation 该维度的文字描述
 * @param evidence   支撑该观察的证据（至少两条、来自不同轮次才成立）
 */
public record SoftSkillObservation(
        String dimension,
        String observation,
        List<ReportEvidence> evidence) {

    public SoftSkillObservation {
        evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
    }
}
