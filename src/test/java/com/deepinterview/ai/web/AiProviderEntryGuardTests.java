package com.deepinterview.ai.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * real 模式、无应用级 Key、无个人默认配置时，三个同步入口都应返回明确引导，
 * 而不是先受理异步任务再在后台静默失败。
 */
@SpringBootTest(properties = {
        "app.ai.mode=real",
        "spring.ai.openai.api-key=not-configured",
        "AI_CONFIG_MASTER_KEY=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.storage.dir=target/ai-provider-entry-guard-test-uploads"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiProviderEntryGuardTests {

    private static final String READY_RESUME_CONTENT = """
            {"name":"张三","skills":["Java","Spring Boot"],"educations":[],
             "projects":[{"name":"订单中心","role":"后端负责人","period":"2025.01-2025.06",
               "techStack":["Spring Boot","MySQL"],
               "duties":[{"title":"核心链路","detail":"负责订单中心核心链路设计与实现"}],
               "achievements":[{"metric":"P99 从 800ms 降到 120ms","evidence":null}]}],
             "workExperiences":[],"certificates":[],"followupCandidates":[]}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void resumeParseInterviewCreateAndReportRetryAllGiveGuidanceWhenNoModelConfigured() throws Exception {
        MockHttpSession session = registerAndLogin("ai-provider-entry-guard@example.com");
        long userId = userId("ai-provider-entry-guard@example.com");

        // 上传/创建简历本身是确定性规则处理，不做模型调用，允许继续；AI 解析入口需要模型。
        MvcResult created = mockMvc.perform(post("/api/v1/resumes/text")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "入口校验简历", "text", "Java 后端工程师简历正文"))))
                .andExpect(status().isCreated())
                .andReturn();
        long resumeId = objectMapper.readTree(
                        created.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("id").asLong();

        mockMvc.perform(post("/api/v1/resumes/" + resumeId + "/parse").with(csrf()).session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("请先在个人中心接入模型")));
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM resume WHERE id = ?",
                String.class, resumeId)).isEqualTo("DRAFT");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM model_call WHERE user_id = ?", Integer.class, userId)).isZero();

        // 准备一份 READY 简历，再调用创建面试入口：应被同一前置校验拦住。
        mockMvc.perform(put("/api/v1/resumes/" + resumeId + "/draft")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + READY_RESUME_CONTENT + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/resumes/" + resumeId + "/confirm")
                        .with(csrf()).session(session))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/interviews")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId
                                + ",\"direction\":\"JAVA_BACKEND\",\"difficulty\":\"JUNIOR\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("请先在个人中心接入模型")));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM interview_session WHERE user_id = ?", Integer.class, userId)).isZero();
        mockMvc.perform(get("/api/v1/interviews").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 手动重试报告入口同样要给出引导，而不是先重置任务。
        long sessionId = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(id), 0) + 1 FROM interview_session", Long.class);
        jdbcTemplate.update("INSERT INTO interview_session (id, user_id, resume_id, resume_snapshot_json, "
                        + "direction, difficulty, status, budget_json, ended_at, created_at, updated_at) "
                        + "VALUES (?, ?, ?, '{}', 'JAVA_BACKEND', 'JUNIOR', 'FINISHED', '{}', "
                        + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                sessionId, userId, resumeId);
        jdbcTemplate.update("INSERT INTO report (session_id, user_id, status, created_at, updated_at) "
                + "VALUES (?, ?, 'FAILED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", sessionId, userId);

        MvcResult retry = mockMvc.perform(post("/api/v1/reports/" + sessionId + "/retry")
                        .with(csrf()).session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("请先在个人中心接入模型")))
                .andReturn();
        JsonNode retryJson = objectMapper.readTree(
                retry.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(retryJson.get("detail").asText()).contains("请先在个人中心接入模型");
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM report WHERE session_id = ?",
                String.class, sessionId)).isEqualTo("FAILED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report_job WHERE session_id = ?", Integer.class, sessionId)).isZero();
    }

    private long userId(String email) {
        Long id = jdbcTemplate.queryForObject("SELECT id FROM app_user WHERE email = ?", Long.class, email);
        assertThat(id).isNotNull();
        return id;
    }

    private MockHttpSession registerAndLogin(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf()).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", email).param("password", "password123"))
                .andExpect(status().isNoContent())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }
}
