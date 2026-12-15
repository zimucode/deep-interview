package com.deepinterview.interview.web;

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
 * 模拟面试后端主流程（Mock AI + H2 + 内存活动态存储）。
 */
@SpringBootTest(properties = {"app.ai.mode=mock", "app.storage.dir=target/test-uploads"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InterviewFlowTests {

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
    void optionsAndInterviewCreateRequireReadyResume() throws Exception {
        mockMvc.perform(get("/api/v1/interviews/options"))
                .andExpect(status().isUnauthorized());

        MockHttpSession session = registerAndLogin("interview-options@example.com");
        mockMvc.perform(get("/api/v1/interviews/options").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.directions[0].value").value("JAVA_BACKEND"))
                .andExpect(jsonPath("$.difficulties.length()").value(3))
                .andExpect(jsonPath("$.difficulties[0].value").value("JUNIOR"))
                .andExpect(jsonPath("$.difficulties[0].questionCount").value(8))
                .andExpect(jsonPath("$.difficulties[1].questionCount").value(10))
                .andExpect(jsonPath("$.difficulties[2].questionCount").value(12));

        long draftResumeId = createTextResume(session, false);
        mockMvc.perform(post("/api/v1/interviews")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(draftResumeId, "JUNIOR")))
                .andExpect(status().isConflict());
    }

    @Test
    void planReadyThenFollowUpCapNextHintSkipAndFinish() throws Exception {
        MockHttpSession session = registerAndLogin("interview-flow@example.com");
        long resumeId = createTextResume(session, true);

        MvcResult created = mockMvc.perform(post("/api/v1/interviews")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(resumeId, "JUNIOR")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.questionCount").value(8))
                .andReturn();
        long id = readJson(created).get("id").asLong();

        JsonNode ready = awaitPlanReady(session, id);
        assertThat(ready.get("planOverview").size()).isEqualTo(8);
        assertThat(ready.get("budget").get("mainQuestions").asInt()).isEqualTo(8);
        assertThat(ready.get("budget").has("totalSeconds")).isFalse();
        assertThat(ready.get("planOverview").get(0).has("questionIntent")).isFalse();
        assertThat(ready.get("planOverview").get(0).has("rubric")).isFalse();

        // 创建后修改 READY 简历，不影响已生成的计划与快照
        mockMvc.perform(put("/api/v1/resumes/" + resumeId + "/draft")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":{"name":"张三","skills":["Go"],
                                 "projects":[{"name":"新项目名","role":"后端","duties":[],"achievements":[],"techStack":[]}]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
        JsonNode afterResumeEdit = getDetail(session, id);
        assertThat(afterResumeEdit.get("planOverview").toString()).contains("订单中心");

        // 另一个用户不能读取，未登录也不行
        MockHttpSession other = registerAndLogin("interview-flow-other@example.com");
        mockMvc.perform(get("/api/v1/interviews/" + id).session(other)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/interviews/" + id)).andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/interviews/" + id + "/start").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.startedAt").isNotEmpty())
                .andExpect(jsonPath("$.mainAsked").doesNotExist())
                .andExpect(jsonPath("$.progress.mainAsked").value(1));
        JsonNode afterStart = getDetail(session, id);
        assertThat(afterStart.get("progress").get("mainAsked").asInt()).isEqualTo(1);
        assertThat(afterStart.get("turns").size()).isEqualTo(1);

        // 连续追问 3 次；第 4 次即使模型仍建议 FOLLOW_UP，也必须强制换题
        for (int i = 1; i <= 3; i++) {
            String sse = submit(session, id, "m-follow-" + i, "不完整回答" + i);
            assertThat(sse).contains("event:message", "event:state", "event:done");
            assertThat(sse).contains("\"action\":\"FOLLOW_UP\"");
        }
        JsonNode after3 = getDetail(session, id);
        assertThat(after3.get("progress").get("followupsUsed").asInt()).isEqualTo(3);
        assertThat(after3.get("progress").get("mainAsked").asInt()).isEqualTo(1);
        assertThat(after3.get("progress").get("currentItemFollowupsUsed").asInt()).isEqualTo(3);

        String forcedNext = submit(session, id, "m-follow-4", "不完整回答4");
        assertThat(forcedNext).contains("\"action\":\"NEXT\"");
        JsonNode afterNext = getDetail(session, id);
        assertThat(afterNext.get("progress").get("mainAsked").asInt()).isEqualTo(2);
        assertThat(afterNext.get("progress").get("currentItemFollowupsUsed").asInt()).isZero();

        // 说「不会」：模型建议 NEXT，不追问
        String dontKnow = submit(session, id, "m-dontknow", "不会，我不了解");
        assertThat(dontKnow).contains("\"action\":\"NEXT\"");
        JsonNode afterDontKnow = getDetail(session, id);
        assertThat(afterDontKnow.get("progress").get("mainAsked").asInt()).isEqualTo(3);

        // 提示每题最多一次；第二次 409
        mockMvc.perform(post("/api/v1/interviews/" + id + "/hint").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hintUsed").doesNotExist())
                .andExpect(jsonPath("$.progress.hintUsed").value(1));
        mockMvc.perform(post("/api/v1/interviews/" + id + "/hint").with(csrf()).session(session))
                .andExpect(status().isConflict());

        // 跳过当前题，进入下一题
        mockMvc.perform(post("/api/v1/interviews/" + id + "/skip").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progress.mainAsked").value(4));

        // 主动结束：写入 ended_at / elapsed_seconds 并归档
        MvcResult finished = mockMvc.perform(post("/api/v1/interviews/" + id + "/finish")
                        .with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINISHED"))
                .andExpect(jsonPath("$.endReason").value("USER_ENDED"))
                .andExpect(jsonPath("$.elapsedSeconds").isNumber())
                .andReturn();
        JsonNode finishedBody = readJson(finished);
        long elapsed = finishedBody.get("elapsedSeconds").asLong();
        assertThat(elapsed).isGreaterThanOrEqualTo(0);
        assertThat(finishedBody.get("endedAt").isNull()).isFalse();

        // 结束后可从 MySQL 归档再次读取
        JsonNode archived = getDetail(session, id);
        assertThat(archived.get("status").asText()).isEqualTo("FINISHED");
        assertThat(archived.get("turns").size()).isEqualTo(finishedBody.get("turns").size());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM interview_session WHERE id = ?", Integer.class, id)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM interview_plan_item WHERE session_id = ?", Integer.class, id)).isEqualTo(8);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT elapsed_seconds FROM interview_session WHERE id = ?", Long.class, id)).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM turn_evaluation WHERE session_id = ?", Integer.class, id)).isEqualTo(5);
        // 归档快照仍是创建时内容
        String snapshot = jdbcTemplate.queryForObject(
                "SELECT resume_snapshot_json FROM interview_session WHERE id = ?", String.class, id);
        assertThat(snapshot).contains("订单中心").doesNotContain("新项目名");

        // 删除已归档记录
        mockMvc.perform(delete("/api/v1/interviews/" + id).with(csrf()).session(session))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/interviews/" + id).session(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void severeConductCanEndInterviewEarly() throws Exception {
        MockHttpSession session = registerAndLogin("interview-conduct@example.com");
        long resumeId = createTextResume(session, true);
        long id = createInterview(session, resumeId, "JUNIOR");
        awaitPlanReady(session, id);
        mockMvc.perform(post("/api/v1/interviews/" + id + "/start").with(csrf()).session(session))
                .andExpect(status().isOk());

        String sse = submit(session, id, "m-conduct", "辱骂面试官");
        assertThat(sse).contains("\"action\":\"END\"");

        JsonNode finished = getDetail(session, id);
        assertThat(finished.get("status").asText()).isEqualTo("FINISHED");
        assertThat(finished.get("endReason").asText()).isEqualTo("CONDUCT_END");
        assertThat(finished.get("turns").toString()).contains("CLOSING");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM interview_session WHERE id = ?", String.class, id)).isEqualTo("FINISHED");
    }

    @Test
    void deleteRequiresOwnerAndCsrf() throws Exception {
        MockHttpSession owner = registerAndLogin("interview-delete-owner@example.com");
        long resumeId = createTextResume(owner, true);
        long id = createInterview(owner, resumeId, "JUNIOR");
        awaitPlanReady(owner, id);

        // 未登录 401，没有 CSRF 403，他人 404，且均不改变原记录
        mockMvc.perform(delete("/api/v1/interviews/" + id).with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/interviews/" + id).session(owner))
                .andExpect(status().isForbidden());
        MockHttpSession other = registerAndLogin("interview-delete-other@example.com");
        mockMvc.perform(delete("/api/v1/interviews/" + id).with(csrf()).session(other))
                .andExpect(status().isNotFound());
        assertThat(getDetail(owner, id).get("status").asText()).isEqualTo("PLAN_READY");

        // 删除进行中的活动态记录：204，随后不可读取，重复删除 404
        mockMvc.perform(delete("/api/v1/interviews/" + id).with(csrf()).session(owner))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/interviews/" + id).session(owner))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/interviews/" + id).with(csrf()).session(owner))
                .andExpect(status().isNotFound());

        // 已归档记录被删除后，面试主表与子表记录一并清理
        long archivedId = createInterview(owner, resumeId, "JUNIOR");
        awaitPlanReady(owner, archivedId);
        mockMvc.perform(post("/api/v1/interviews/" + archivedId + "/start")
                        .with(csrf()).session(owner))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/interviews/" + archivedId + "/finish")
                        .with(csrf()).session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINISHED"));
        mockMvc.perform(delete("/api/v1/interviews/" + archivedId).with(csrf()).session(owner))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM interview_session WHERE id = ?", Integer.class, archivedId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM interview_turn WHERE session_id = ?", Integer.class, archivedId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM turn_evaluation WHERE session_id = ?", Integer.class, archivedId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM interview_plan_item WHERE session_id = ?", Integer.class, archivedId)).isZero();
        mockMvc.perform(get("/api/v1/interviews/" + archivedId).session(owner))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- helpers

    private String createBody(long resumeId, String difficulty) {
        return "{\"resumeId\":" + resumeId + ",\"direction\":\"JAVA_BACKEND\",\"difficulty\":\""
                + difficulty + "\"}";
    }

    private long createInterview(MockHttpSession session, long resumeId, String difficulty) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/interviews")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(resumeId, difficulty)))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(created).get("id").asLong();
    }

    private JsonNode awaitPlanReady(MockHttpSession session, long id) throws Exception {
        JsonNode detail = null;
        for (int i = 0; i < 100; i++) {
            detail = getDetail(session, id);
            String status = detail.get("status").asText();
            if ("PLAN_READY".equals(status)) {
                return detail;
            }
            if ("PLAN_FAILED".equals(status)) {
                throw new AssertionError("计划生成失败: " + detail);
            }
            Thread.sleep(50);
        }
        throw new AssertionError("等待计划超时: " + detail);
    }

    private JsonNode getDetail(MockHttpSession session, long id) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/interviews/" + id).session(session))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result);
    }

    private String submit(MockHttpSession session, long id, String clientMessageId, String content)
            throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "clientMessageId", clientMessageId, "content", content));
        MvcResult result = mockMvc.perform(post("/api/v1/interviews/" + id + "/turns")
                        .with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private long createTextResume(MockHttpSession session, boolean confirm) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/resumes/text")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"面试测试简历\",\"text\":\"Java 后端工程师简历正文\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readJson(created).get("id").asLong();
        mockMvc.perform(put("/api/v1/resumes/" + id + "/draft")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + READY_RESUME_CONTENT + "}"))
                .andExpect(status().isOk());
        if (confirm) {
            mockMvc.perform(post("/api/v1/resumes/" + id + "/confirm")
                            .with(csrf()).session(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("READY"));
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

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
