package com.deepinterview.report.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
 * 报告分析主流程（Mock AI + H2 + 内存活动态存储）。
 */
@SpringBootTest(properties = {"app.ai.mode=mock", "app.storage.dir=target/test-uploads"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportFlowTests {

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
    void finishedInterviewProducesReportWithEvidenceAndOwnership() throws Exception {
        MockHttpSession owner = registerAndLogin("report-owner@example.com");
        long resumeId = createTextResume(owner, true);
        long sessionId = createInterview(owner, resumeId);

        mockMvc.perform(post("/api/v1/interviews/" + sessionId + "/start")
                        .with(csrf()).session(owner))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/interviews/" + sessionId + "/turns")
                        .with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "clientMessageId", "report-answer-1",
                                "content", "我用线程池处理并发请求，通过限流保护下游服务。"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/interviews/" + sessionId + "/finish")
                        .with(csrf()).session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINISHED"));

        // 面试归档后创建报告任务；生成是异步的，轮询等待结果
        JsonNode detail = awaitReport(owner, sessionId);
        assertThat(detail.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(detail.get("content").get("summary").asText()).isNotBlank();
        assertThat(detail.get("content").get("technical").size()).isGreaterThan(0);
        assertThat(detail.get("completenessNote").asText()).contains("实际作答");

        // 技术维度的证据必须能定位到候选人原话
        JsonNode technical = detail.get("content").get("technical").get(0);
        assertThat(technical.get("dimension").asText()).isEqualTo("技术正确性");
        assertThat(technical.get("score").asInt()).isBetween(1, 5);
        assertThat(technical.get("evidence").size()).isGreaterThan(0);
        assertThat(technical.get("evidence").get(0).get("quote").asText())
                .contains("线程池");

        // 逐题分析存在且带原文引用
        JsonNode perQuestion = detail.get("content").get("perQuestion");
        assertThat(perQuestion.size()).isGreaterThan(0);
        assertThat(perQuestion.get(0).get("evidence").size()).isGreaterThan(0);

        // 报告任务与步骤都已落库
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report WHERE session_id = ?", Integer.class, sessionId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report_job WHERE session_id = ?", Integer.class, sessionId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report_job_step WHERE session_id = ?", Integer.class, sessionId))
                .isGreaterThan(0);

        // 列表接口能看到本场报告
        mockMvc.perform(get("/api/v1/reports").session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sessionId").value(sessionId))
                .andExpect(jsonPath("$[0].status").value("SUCCEEDED"));

        // 越权与未登录
        MockHttpSession other = registerAndLogin("report-other@example.com");
        mockMvc.perform(get("/api/v1/reports/" + sessionId).session(other))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/reports/" + sessionId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/reports")).andExpect(status().isUnauthorized());

        // 删除面试记录时报告一并清理
        mockMvc.perform(delete("/api/v1/interviews/" + sessionId).with(csrf()).session(owner))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report WHERE session_id = ?", Integer.class, sessionId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report_job_step WHERE session_id = ?", Integer.class, sessionId)).isZero();
    }

    @Test
    void reportOfUnknownInterviewIsNotFound() throws Exception {
        MockHttpSession session = registerAndLogin("report-missing@example.com");
        mockMvc.perform(get("/api/v1/reports/999999").session(session))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/reports/999999/retry").with(csrf()).session(session))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode awaitReport(MockHttpSession session, long sessionId) throws Exception {
        JsonNode detail = null;
        for (int i = 0; i < 200; i++) {
            MvcResult result = mockMvc.perform(get("/api/v1/reports/" + sessionId).session(session))
                    .andExpect(status().isOk())
                    .andReturn();
            detail = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
            String status = detail.get("status").asText();
            if ("SUCCEEDED".equals(status) || "FAILED".equals(status)) {
                return detail;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("等待报告生成超时: " + detail);
    }

    private long createInterview(MockHttpSession session, long resumeId) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/interviews")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId
                                + ",\"direction\":\"JAVA_BACKEND\",\"difficulty\":\"JUNIOR\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("id").asLong();
        for (int i = 0; i < 100; i++) {
            MvcResult result = mockMvc.perform(get("/api/v1/interviews/" + id).session(session))
                    .andExpect(status().isOk())
                    .andReturn();
            String status = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                    .get("status").asText();
            if ("PLAN_READY".equals(status)) {
                return id;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("等待面试计划超时");
    }

    private long createTextResume(MockHttpSession session, boolean confirm) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/resumes/text")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"报告测试简历\",\"text\":\"Java 后端工程师简历正文\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("id").asLong();
        mockMvc.perform(put("/api/v1/resumes/" + id + "/draft")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + READY_RESUME_CONTENT + "}"))
                .andExpect(status().isOk());
        if (confirm) {
            mockMvc.perform(post("/api/v1/resumes/" + id + "/confirm").with(csrf()).session(session))
                    .andExpect(status().isOk());
        }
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
