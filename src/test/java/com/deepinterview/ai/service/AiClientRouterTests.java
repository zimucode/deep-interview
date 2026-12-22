package com.deepinterview.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.mapper.AiProviderMapper;
import com.deepinterview.ai.mapper.AiProviderRecord;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/**
 * AiClientRouter 的三级优先级：Mock 模式 &gt; 用户默认配置 &gt; 应用级客户端。
 */
class AiClientRouterTests {

    private final AiClient applicationClient = mock(AiClient.class);
    private final AiProviderMapper mapper = mock(AiProviderMapper.class);
    private final ApiKeyCipher cipher = mock(ApiKeyCipher.class);
    private final UserAiClientFactory factory = mock(UserAiClientFactory.class);

    @Test
    void mockModeWinsEvenWhenUserHasDefaultConfig() {
        AiClientRouter router = new AiClientRouter("mock", "not-configured", applicationClient,
                mapper, cipher, factory);

        assertThat(router.isMockMode()).isTrue();
        assertThat(router.resolveForUser(7L)).isSameAs(applicationClient);
        verifyNoInteractions(mapper, cipher, factory);
    }

    @Test
    void realModeWithoutDefaultConfigFallsBackToApplicationClient() {
        when(mapper.findActiveByUserId(7L)).thenReturn(null);
        AiClientRouter router = new AiClientRouter("real", "not-configured", applicationClient,
                mapper, cipher, factory);

        assertThat(router.resolveForUser(7L)).isSameAs(applicationClient);
        verifyNoInteractions(cipher, factory);
    }

    @Test
    void realModeWithDefaultConfigUsesUserSpecificClient() {
        AiProviderRecord active = activeRecord();
        AiClient userClient = mock(AiClient.class);
        when(mapper.findActiveByUserId(7L)).thenReturn(active);
        when(cipher.decrypt("ciphertext")).thenReturn("sk-user-key");
        when(factory.create(active, "sk-user-key")).thenReturn(userClient);
        AiClientRouter router = new AiClientRouter("real", "not-configured", applicationClient,
                mapper, cipher, factory);

        assertThat(router.resolveForUser(7L)).isSameAs(userClient);
    }

    @Test
    void mockModeAlwaysPassesEntryGuard() {
        AiClientRouter router = new AiClientRouter("mock", "not-configured", applicationClient,
                mapper, cipher, factory);

        router.requireConfigured(7L);

        verifyNoInteractions(mapper);
    }

    @Test
    void realModeWithApplicationKeyPassesEntryGuard() {
        AiClientRouter router = new AiClientRouter("real", "sk-app-level", applicationClient,
                mapper, cipher, factory);

        router.requireConfigured(7L);

        verifyNoInteractions(mapper);
    }

    @Test
    void realModeWithUserDefaultPassesEntryGuard() {
        when(mapper.findActiveByUserId(7L)).thenReturn(activeRecord());
        AiClientRouter router = new AiClientRouter("real", "not-configured", applicationClient,
                mapper, cipher, factory);

        router.requireConfigured(7L);
    }

    @Test
    void realModeWithoutAnyModelFailsWithGuidance() {
        when(mapper.findActiveByUserId(7L)).thenReturn(null);
        AiClientRouter router = new AiClientRouter("real", "not-configured", applicationClient,
                mapper, cipher, factory);

        assertThatThrownBy(() -> router.requireConfigured(7L))
                .isInstanceOf(AiProviderNotConfiguredException.class)
                .hasMessageContaining("请先在个人中心接入模型");
    }

    private AiProviderRecord activeRecord() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 10, 0);
        return new AiProviderRecord(11L, 7L, "DEEPSEEK", "https://api.deepseek.com",
                "deepseek-chat", "ciphertext", "CONNECTED", now, true, now, now);
    }
}
