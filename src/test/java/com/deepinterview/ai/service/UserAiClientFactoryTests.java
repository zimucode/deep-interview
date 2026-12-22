package com.deepinterview.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.mapper.AiProviderRecord;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/**
 * 用户模型客户端工厂的缓存 key 与更新失效。
 */
class UserAiClientFactoryTests {

    @Test
    void reusesClientForSameConfigVersionAndBuildsNewOneAfterUpdate() {
        UserAiClientFactory factory = new UserAiClientFactory(0.2, 1024);
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 17, 10, 0);
        AiProviderRecord record = new AiProviderRecord(11L, 7L, "DEEPSEEK", "https://api.deepseek.com",
                "deepseek-chat", "ciphertext", "UNVERIFIED", null, false, createdAt, createdAt);

        AiClient first = factory.create(record, "sk-test-key");
        AiClient again = factory.create(record, "sk-test-key");

        assertThat(again).isSameAs(first);
        assertThat(first.modelName()).isEqualTo("deepseek-chat");
        assertThat(first.providerName()).isEqualTo("DEEPSEEK");

        AiProviderRecord updated = new AiProviderRecord(11L, 7L, "DEEPSEEK", "https://api.deepseek.com",
                "deepseek-reasoner", "new-ciphertext", "UNVERIFIED", null, false,
                createdAt, createdAt.plusSeconds(1));
        AiClient rebuilt = factory.create(updated, "sk-new-key");

        assertThat(rebuilt).isNotSameAs(first);
        assertThat(rebuilt.modelName()).isEqualTo("deepseek-reasoner");

        factory.evict(11L);
        AiClient afterEvict = factory.create(record, "sk-test-key");
        assertThat(afterEvict).isNotSameAs(first);
    }
}
