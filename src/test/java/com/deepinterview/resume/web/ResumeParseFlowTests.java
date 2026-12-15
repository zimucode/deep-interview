package com.deepinterview.resume.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

/**
 * AI 解析流程（Mock 模式，不需要真实密钥）。
 */
@SpringBootTest(properties = {"app.ai.mode=mock", "app.storage.dir=target/test-uploads"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResumeParseFlowTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void parseTriggersAsyncJobAndFillsDraft() throws Exception {
        MockHttpSession session = registerAndLogin("parse-flow@example.com");

        MvcResult created = mockMvc.perform(post("/api/v1/resumes/text")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"待解析简历\",\"text\":\"简历原文内容，用于测试 AI 解析流程\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readJson(created).get("id").asLong();

        mockMvc.perform(post("/api/v1/resumes/" + id + "/parse").with(csrf()).session(session))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PARSING"));

        JsonNode detail = awaitParsed(session, id);
        assertThat(detail.get("status").asText()).isEqualTo("DRAFT");
        JsonNode draft = detail.get("draft");
        assertThat(draft.get("schemaVersion").asText()).isEqualTo("resume.v4");
        assertThat(draft.get("name").asText()).isEqualTo("张三");
        assertThat(draft.get("phone").asText()).isEqualTo("13800138000");
        assertThat(draft.get("email").asText()).isEqualTo("zhangsan@example.com");
        assertThat(draft.get("birthDate").asText()).isEqualTo("2003-01");
        assertThat(draft.get("location").asText()).isEqualTo("浙江杭州");
        assertThat(draft.get("educations").get(0).get("school").asText()).isEqualTo("示例大学");
        assertThat(draft.get("educations").get(0).get("degree").asText()).isEqualTo("本科");
        assertThat(draft.get("workExperiences").get(0).get("position").asText()).isEqualTo("Java 后端开发实习生");
        assertThat(draft.get("workExperiences").get(0).get("type").asText()).isEqualTo("INTERNSHIP");
        assertThat(draft.get("workExperiences").get(0).get("startDate").asText()).isEqualTo("2024-07");
        assertThat(draft.get("skills").get(0).asText()).isEqualTo("Java");
        assertThat(draft.get("certificates").get(0).get("name").asText()).isEqualTo("示例竞赛省赛二等奖");
        assertThat(draft.get("projects").get(0).get("name").asText()).isEqualTo("示例项目");
        assertThat(draft.get("projects").get(0).get("duties").get(0).get("title").asText()).isEqualTo("核心链路设计");
        assertThat(draft.get("projects").get(0).get("duties").get(0).get("detail").asText()).isNotBlank();

        Integer calls = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM model_call WHERE purpose = 'RESUME_PARSE' AND status = 'SUCCEEDED'",
                Integer.class);
        assertThat(calls).isNotNull().isGreaterThanOrEqualTo(1);
    }

    @Test
    void parseIsAllowedForConfirmedResumeAndReturnsToDraft() throws Exception {
        MockHttpSession session = registerAndLogin("parse-ready@example.com");

        MvcResult created = mockMvc.perform(post("/api/v1/resumes/text")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"可确认简历\",\"text\":\"简历原文内容\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readJson(created).get("id").asLong();

        // 先填内容再确认
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/resumes/" + id + "/draft")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":{\"skills\":[\"Java\"]}}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/resumes/" + id + "/confirm").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));

        mockMvc.perform(post("/api/v1/resumes/" + id + "/parse").with(csrf()).session(session))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PARSING"));

        JsonNode reparsed = awaitParsed(session, id);
        assertThat(reparsed.get("status").asText()).isEqualTo("DRAFT");
        assertThat(reparsed.get("draft").get("name").asText()).isEqualTo("张三");
        assertThat(reparsed.get("confirmed").get("skills").get(0).asText()).isEqualTo("Java");

        mockMvc.perform(post("/api/v1/resumes/" + id + "/confirm").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.confirmed.name").value("张三"));
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode awaitParsed(MockHttpSession session, long id) throws Exception {
        JsonNode detail = null;
        for (int i = 0; i < 50; i++) {
            MvcResult result = mockMvc.perform(get("/api/v1/resumes/" + id).session(session))
                    .andExpect(status().isOk())
                    .andReturn();
            detail = readJson(result);
            if (!"PARSING".equals(detail.get("status").asText())) {
                return detail;
            }
            Thread.sleep(100);
        }
        return detail;
    }

    private MockHttpSession registerAndLogin(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", email)
                        .param("password", "password123"))
                .andExpect(status().isNoContent())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
