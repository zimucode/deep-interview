package com.deepinterview.report.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 一份报告的完整内容。
 *
 * <p>初版以文字描述为主（前端按段落展示），后续导出 PDF 时直接复用同一份结构。
 */
public record ReportContent(
        String summary,
        List<TechnicalDimension> technical,
        List<SoftSkillObservation> softSkills,
        List<PerQuestionAnalysis> perQuestion,
        List<Improvement> improvements,
        String completenessNote,
        String modelName,
        String promptVersion) {

    public ReportContent {
        technical = technical == null ? new ArrayList<>() : new ArrayList<>(technical);
        softSkills = softSkills == null ? new ArrayList<>() : new ArrayList<>(softSkills);
        perQuestion = perQuestion == null ? new ArrayList<>() : new ArrayList<>(perQuestion);
        improvements = improvements == null ? new ArrayList<>() : new ArrayList<>(improvements);
    }
}
