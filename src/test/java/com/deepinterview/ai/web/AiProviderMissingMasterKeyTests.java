package com.deepinterview.ai.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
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
import tools.jackson.databind.ObjectMapper;

/**
 * real 模式下缺少 AI_CONFIG_MASTER_KEY：应用能启动，但相关接口返回明确的 ProblemDetail。
 */
@SpringBootTest(properties = {
        "AI_CONFIG_MASTER_KEY=",
        "app.ai.mode=real",
        "spring.ai.openai.api-key=not-configured",
        "app.storage.dir=target/ai-provider-missing-key-test-uploads"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiProviderMissingMasterKeyTests {

    private static final String SECRET = "sk-should-never-leak-123456";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void missingMasterKeyReturnsExplicitProblemDetailForSaveAndTest() throws Exception {
        MockHttpSession session = registerAndLogin("ai-provider-missing-key@example.com");
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE email = ?", Long.class, "ai-provider-missing-key@example.com");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("baseUrl", "https://api.deepseek.com");
        body.put("model", "deepseek-chat");
        body.put("apiKey", SECRET);

        MvcResult saveResponse = mockMvc.perform(put("/api/v1/ai-providers/DEEPSEEK")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Service Unavailable"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("AI_CONFIG_MASTER_KEY")))
                .andReturn();
        assertThat(saveResponse.getResponse().getContentAsString(StandardCharsets.UTF_8)).doesNotContain(SECRET);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_ai_provider WHERE user_id = ?", Integer.class, userId)).isZero();

        // 列表不依赖主密钥，可以正常看到已保存的配置（但看不到 Key）。
        jdbcTemplate.update("INSERT INTO user_ai_provider (user_id, provider, base_url, model, "
                        + "encrypted_api_key, status, is_active) VALUES (?, 'DEEPSEEK', ?, ?, ?, 'UNVERIFIED', 0)",
                userId, "https://api.deepseek.com", "deepseek-chat", "dummy-cipher-value");
        MvcResult listResponse = mockMvc.perform(get("/api/v1/ai-providers").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hasKey").value(true))
                .andReturn();
        String listBody = listResponse.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(listBody).doesNotContain("dummy-cipher-value").doesNotContain(SECRET);

        // real 模式测试连接需要解密 Key，缺少主密钥时同样返回 503 ProblemDetail，而不是静默失败。
        MvcResult testResponse = mockMvc.perform(post("/api/v1/ai-providers/DEEPSEEK/test")
                        .with(csrf()).session(session))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Service Unavailable"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("AI_CONFIG_MASTER_KEY")))
                .andReturn();
        assertThat(testResponse.getResponse().getContentAsString(StandardCharsets.UTF_8)).doesNotContain(SECRET);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM user_ai_provider WHERE user_id = ?", String.class, userId))
                .isEqualTo("UNVERIFIED");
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
