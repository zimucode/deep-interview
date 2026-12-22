package com.deepinterview.report.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * 整场报告汇总模型的结构化输出。
 *
 * <p>只基于逐题分析结果生成，不重新读取原始对话；证据引用同样需要服务端校验。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReportSummaryDraft(
        String summary,
        List<TechnicalDraft> technical,
        List<SoftSkillDraft> softSkills,
        List<ImprovementDraft> improvements) {

    public ReportSummaryDraft {
        technical = technical == null ? new ArrayList<>() : new ArrayList<>(technical);
        softSkills = softSkills == null ? new ArrayList<>() : new ArrayList<>(softSkills);
        improvements = improvements == null ? new ArrayList<>() : new ArrayList<>(improvements);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TechnicalDraft(
            String dimension,
            Integer score,
            String description,
            List<QuestionAnalysisDraft.EvidenceDraft> evidence) {

        public TechnicalDraft {
            evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SoftSkillDraft(
            String dimension,
            String observation,
            List<QuestionAnalysisDraft.EvidenceDraft> evidence) {

        public SoftSkillDraft {
            evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ImprovementDraft(String title, String suggestion) {
    }
}
