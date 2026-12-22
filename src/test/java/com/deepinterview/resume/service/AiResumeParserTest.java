package com.deepinterview.resume.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.deepinterview.ai.service.AiClientRouter;
import com.deepinterview.resume.domain.ResumeContent;
import org.mockito.Mockito;
import org.junit.jupiter.api.Test;

class AiResumeParserTest {

    private final AiResumeParser parser = new AiResumeParser(
            Mockito.mock(AiClientRouter.class),
            new com.deepinterview.ai.ModelCallRecorder(null),
            new tools.jackson.databind.ObjectMapper(),
            20000);

    @Test
    void extractsJsonFromCodeFence() {
        String text = """
                ```json
                {"schemaVersion":"resume.v1","summary":"一段摘要","skills":["Java"],"projects":[],
                 "workExperiences":[],"educations":[],"followupCandidates":[]}
                ```
                """;
        ResumeContent content = parser.readContent(text);
        assertThat(content).isNotNull();
        assertThat(content.summary()).isEqualTo("一段摘要");
        assertThat(content.skills()).containsExactly("Java");
    }

    @Test
    void extractsJsonSurroundedByExplanation() {
        String text = "好的，这是解析结果：\n{\"schemaVersion\":\"resume.v1\",\"summary\":\"摘要\"}\n希望对你有帮助";
        ResumeContent content = parser.readContent(text);
        assertThat(content).isNotNull();
        assertThat(content.summary()).isEqualTo("摘要");
    }

    @Test
    void returnsNullForNonJson() {
        assertThat(parser.readContent("完全不是 JSON 的内容")).isNull();
        assertThat(parser.readContent("")).isNull();
    }

    @Test
    void dropsEvidenceNotFoundInRawText() {
        String json = """
                {"schemaVersion":"resume.v1","skills":[],"projects":[
                  {"name":"项目","duties":[],"achievements":[
                     {"metric":"真实指标","evidence":"简历里的原文片段"},
                     {"metric":"编造的指标","evidence":"原文中根本没有这句话"}]}],
                 "workExperiences":[],"educations":[],"followupCandidates":[]}
                """;
        ResumeContent content = parser.readContent(json);
        assertThat(content).isNotNull();

        parser.verifyEvidence(content, "这是简历里的原文片段，请核对");

        assertThat(content.projects().get(0).achievements()).hasSize(1);
        assertThat(content.projects().get(0).achievements().get(0).metric()).isEqualTo("真实指标");
    }

    @Test
    void promptDefinesTheFixedResumeJsonStandard() {
        String prompt = ResumeParsePrompt.systemPrompt();

        // 固定顶层字段
        assertThat(prompt).contains("\"name\"", "\"phone\"", "\"email\"", "\"birthDate\"", "\"location\"");
        assertThat(prompt).contains("\"educations\"", "\"workExperiences\"", "\"projects\"",
                "\"skills\"", "\"certificates\"");
        // 教育经历固定子字段
        assertThat(prompt).contains("\"school\"", "\"major\"", "\"period\"", "\"degree\"");
        // 工作经历固定子字段
        assertThat(prompt).contains("\"company\"", "\"position\"", "\"startDate\"", "\"endDate\"", "\"description\"");
        assertThat(prompt).contains("INTERNSHIP", "FULL_TIME");
        assertThat(prompt).contains("\"title\"", "\"detail\"");
        assertThat(ResumeParsePrompt.PROMPT_VERSION).isEqualTo("resume.parse.v4");
    }
}
