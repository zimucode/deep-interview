package com.deepinterview.ai.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deepinterview.ai.service.AiProviderService;
import com.deepinterview.ai.service.ApiKeyCipher;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
 * 个人模型接入的接口与持久化行为（Mock AI + H2）。
 */
@SpringBootTest(properties = {
        "AI_CONFIG_MASTER_KEY=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.storage.dir=target/ai-provider-test-uploads"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiProviderFlowTests {

    private static final String SECRET = "sk-test-secret-123456";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApiKeyCipher apiKeyCipher;

    @Autowired
    private AiProviderService aiProviderService;

    @Test
    void savesEncryptedKeyKeepsItOnBlankEditAndTestsViaMockModelCall() throws Exception {
        MockHttpSession owner = registerAndLogin("ai-provider-owner@example.com");
        long userId = userId("ai-provider-owner@example.com");

        mockMvc.perform(get("/api/v1/ai-providers").session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        MvcResult created = mockMvc.perform(put("/api/v1/ai-providers/deepseek")
                        .with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON)
                        .content(payload("https://api.deepseek.com", "deepseek-chat", SECRET)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("DEEPSEEK"))
                .andExpect(jsonPath("$.baseUrl").value("https://api.deepseek.com"))
                .andExpect(jsonPath("$.model").value("deepseek-chat"))
                .andExpect(jsonPath("$.status").value("UNVERIFIED"))
                .andExpect(jsonPath("$.isActive").value(false))
                .andExpect(jsonPath("$.hasKey").value(true))
                .andReturn();
        String createdBody = created.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(createdBody).doesNotContain(SECRET).doesNotContain("encryptedApiKey");

        String encryptedBefore = jdbcTemplate.queryForObject(
                "SELECT encrypted_api_key FROM user_ai_provider WHERE user_id = ? AND provider = 'DEEPSEEK'",
                String.class, userId);
        assertThat(encryptedBefore).isNotBlank().isNotEqualTo(SECRET).doesNotContain(SECRET);
        assertThat(apiKeyCipher.decrypt(encryptedBefore)).isEqualTo(SECRET);
        assertThat(createdBody).doesNotContain(encryptedBefore);

        // 直接序列化 DTO，确认既不暴露明文也没有密文字段。
        String dtoJson = objectMapper.writeValueAsString(aiProviderService.list(userId));
        assertThat(dtoJson).doesNotContain(SECRET).doesNotContain(encryptedBefore)
                .doesNotContain("encryptedApiKey");

        // 编辑时留空 Key：沿用旧密文，模型名更新，状态回到待验证。
        MvcResult edited = mockMvc.perform(put("/api/v1/ai-providers/DEEPSEEK")
                        .with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON)
                        .content(payload("https://api.deepseek.com", "deepseek-reasoner", "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("deepseek-reasoner"))
                .andExpect(jsonPath("$.status").value("UNVERIFIED"))
                .andExpect(jsonPath("$.hasKey").value(true))
                .andReturn();
        assertThat(edited.getResponse().getContentAsString(StandardCharsets.UTF_8)).doesNotContain(SECRET);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT encrypted_api_key FROM user_ai_provider WHERE user_id = ? AND provider = 'DEEPSEEK'",
                String.class, userId)).isEqualTo(encryptedBefore);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_ai_provider WHERE user_id = ? AND last_tested_at IS NULL",
                Integer.class, userId)).isEqualTo(1);

        // Mock 模式下测试连接不真连：成功、写 model_call、更新状态与时间。
        MvcResult tested = mockMvc.perform(post("/api/v1/ai-providers/DEEPSEEK/test")
                        .with(csrf()).session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("连接成功"))
                .andExpect(jsonPath("$.provider.status").value("CONNECTED"))
                .andExpect(jsonPath("$.provider.hasKey").value(true))
                .andReturn();
        String testedBody = tested.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(testedBody).doesNotContain(SECRET).doesNotContain(encryptedBefore);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM user_ai_provider WHERE user_id = ? AND provider = 'DEEPSEEK'",
                String.class, userId)).isEqualTo("CONNECTED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_ai_provider WHERE user_id = ? AND last_tested_at IS NOT NULL",
                Integer.class, userId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT purpose FROM model_call WHERE user_id = ? ORDER BY id DESC LIMIT 1",
                String.class, userId)).isEqualTo("CONFIG_TEST");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM model_call WHERE user_id = ? ORDER BY id DESC LIMIT 1",
                String.class, userId)).isEqualTo("SUCCEEDED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT prompt_version FROM model_call WHERE user_id = ? ORDER BY id DESC LIMIT 1",
                String.class, userId)).isEqualTo(AiProviderService.TEST_PROMPT_VERSION);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM model_call WHERE user_id = ? AND purpose = 'CONFIG_TEST' "
                        + "AND session_id IS NULL", Integer.class, userId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM model_call WHERE user_id = ? AND ("
                        + "COALESCE(error_message, '') LIKE ? OR provider LIKE ? "
                        + "OR model LIKE ? OR COALESCE(prompt_version, '') LIKE ?)",
                Integer.class, userId, "%" + SECRET + "%", "%" + SECRET + "%",
                "%" + SECRET + "%", "%" + SECRET + "%")).isZero();

        // 列表接口只返回本人配置，且响应仍不含任何形式的 Key。
        MvcResult list = mockMvc.perform(get("/api/v1/ai-providers").session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].provider").value("DEEPSEEK"))
                .andExpect(jsonPath("$[0].status").value("CONNECTED"))
                .andReturn();
        String listBody = list.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(listBody).doesNotContain(SECRET).doesNotContain(encryptedBefore)
                .doesNotContain("encryptedApiKey");
    }

    @Test
    void activationKeepsSingleDefaultPerUserAndDeletingDefaultPromotesMostRecentlyUpdated() throws Exception {
        MockHttpSession owner = registerAndLogin("ai-provider-defaults@example.com");
        long userId = userId("ai-provider-defaults@example.com");
        MockHttpSession other = registerAndLogin("ai-provider-defaults-other@example.com");
        long otherId = userId("ai-provider-defaults-other@example.com");

        upsert(owner, "DEEPSEEK", "deepseek-chat", SECRET + "-deepseek");
        upsert(owner, "QWEN", "qwen-plus", SECRET + "-qwen");
        upsert(owner, "OPENAI", "gpt-4.1-mini", SECRET + "-openai");
        upsert(owner, "KIMI", "moonshot-v1-8k", SECRET + "-kimi");
        upsert(other, "DEEPSEEK", "deepseek-chat", SECRET + "-other");

        activate(other, "DEEPSEEK");
        assertThat(activeProviders(otherId)).containsExactly("DEEPSEEK");

        activate(owner, "DEEPSEEK");
        assertThat(activeProviders(userId)).containsExactly("DEEPSEEK");
        assertThat(activeProviders(otherId)).containsExactly("DEEPSEEK");

        activate(owner, "QWEN");
        assertThat(activeProviders(userId)).containsExactly("QWEN");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_ai_provider WHERE user_id = ? AND is_active = 1",
                Integer.class, userId)).isEqualTo(1);
        assertThat(activeProviders(otherId)).containsExactly("DEEPSEEK");

        // 删除非默认配置不影响当前默认。
        mockMvc.perform(delete("/api/v1/ai-providers/KIMI").with(csrf()).session(owner))
                .andExpect(status().isNoContent());
        assertThat(activeProviders(userId)).containsExactly("QWEN");

        // 把剩余两条的最近更新时间设成确定的先后，再删除当前默认 QWEN。
        jdbcTemplate.update("UPDATE user_ai_provider SET updated_at = ? WHERE user_id = ? AND provider = 'DEEPSEEK'",
                Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 8, 0)), userId);
        jdbcTemplate.update("UPDATE user_ai_provider SET updated_at = ? WHERE user_id = ? AND provider = 'OPENAI'",
                Timestamp.valueOf(LocalDateTime.of(2026, 1, 2, 8, 0)), userId);

        mockMvc.perform(delete("/api/v1/ai-providers/QWEN").with(csrf()).session(owner))
                .andExpect(status().isNoContent());
        assertThat(activeProviders(userId)).containsExactly("OPENAI");

        // 再删除默认 OPENAI，默认自动顺延到剩下的 DEEPSEEK。
        mockMvc.perform(delete("/api/v1/ai-providers/OPENAI").with(csrf()).session(owner))
                .andExpect(status().isNoContent());
        assertThat(activeProviders(userId)).containsExactly("DEEPSEEK");

        mockMvc.perform(delete("/api/v1/ai-providers/DEEPSEEK").with(csrf()).session(owner))
                .andExpect(status().isNoContent());
        assertThat(activeProviders(userId)).isEmpty();
        mockMvc.perform(get("/api/v1/ai-providers").session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        assertThat(activeProviders(otherId)).containsExactly("DEEPSEEK");
    }

    @Test
    void isolatesOwnersAndReturnsProblemDetailForMissingOrInvalidConfig() throws Exception {
        mockMvc.perform(get("/api/v1/ai-providers")).andExpect(status().isUnauthorized());

        MockHttpSession owner = registerAndLogin("ai-provider-isolation-owner@example.com");
        MockHttpSession other = registerAndLogin("ai-provider-isolation-other@example.com");
        long ownerId = userId("ai-provider-isolation-owner@example.com");

        upsert(owner, "DEEPSEEK", "deepseek-chat", SECRET);

        mockMvc.perform(get("/api/v1/ai-providers").session(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post("/api/v1/ai-providers/DEEPSEEK/test").with(csrf()).session(other))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").isNotEmpty());
        mockMvc.perform(post("/api/v1/ai-providers/DEEPSEEK/activate").with(csrf()).session(other))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/ai-providers/DEEPSEEK").with(csrf()).session(other))
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_ai_provider WHERE user_id = ?", Integer.class, ownerId)).isEqualTo(1);

        // 新建时 API Key 必填。
        mockMvc.perform(put("/api/v1/ai-providers/DEEPSEEK")
                        .with(csrf()).session(other).contentType(MediaType.APPLICATION_JSON)
                        .content(payload("https://api.example.com/v1", "deepseek-chat", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").value("新建模型配置时 API Key 不能为空"));

        // 非法供应商与非法 Base URL 都是 400 ProblemDetail，且不落库。
        mockMvc.perform(put("/api/v1/ai-providers/UNKNOWN")
                        .with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON)
                        .content(payload("https://api.example.com/v1", "some-model", "sk-another")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("不支持的模型供应商"));
        mockMvc.perform(put("/api/v1/ai-providers/DEEPSEEK")
                        .with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON)
                        .content(payload("ftp://example.com", "deepseek-chat", "sk-another")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Base URL 必须是 http 或 https 地址"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_ai_provider WHERE user_id = ?", Integer.class, ownerId)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- helpers

    private String payload(String baseUrl, String model, String apiKey) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("baseUrl", baseUrl);
        body.put("model", model);
        body.put("apiKey", apiKey);
        return objectMapper.writeValueAsString(body);
    }

    private MvcResult upsert(MockHttpSession session, String provider, String model, String apiKey) throws Exception {
        return mockMvc.perform(put("/api/v1/ai-providers/{provider}", provider)
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content(payload("https://api.example.com/v1", model, apiKey)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value(provider))
                .andExpect(jsonPath("$.hasKey").value(true))
                .andReturn();
    }

    private void activate(MockHttpSession session, String provider) throws Exception {
        mockMvc.perform(post("/api/v1/ai-providers/{provider}/activate", provider)
                        .with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value(provider))
                .andExpect(jsonPath("$.isActive").value(true));
    }

    private List<String> activeProviders(long userId) {
        List<String> result = new ArrayList<>(jdbcTemplate.queryForList(
                "SELECT provider FROM user_ai_provider WHERE user_id = ? AND is_active = 1 ORDER BY id",
                String.class, userId));
        return result;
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
