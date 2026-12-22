package com.deepinterview.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/**
 * API Key 的 AES-GCM 加解密与主密钥错误场景。
 */
class ApiKeyCipherTests {

    private static final String MASTER_KEY = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    private static final String OTHER_MASTER_KEY = Base64.getEncoder().encodeToString(
            "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));

    private static final String PLAIN_KEY = "sk-test-用户密钥-123456";

    @Test
    void encryptsAndDecryptsWithRandomIv() {
        ApiKeyCipher cipher = new ApiKeyCipher(MASTER_KEY);
        assertThat(cipher.isAvailable()).isTrue();

        String first = cipher.encrypt(PLAIN_KEY);
        String second = cipher.encrypt(PLAIN_KEY);

        assertThat(first).isNotBlank().isNotEqualTo(PLAIN_KEY).doesNotContain(PLAIN_KEY);
        assertThat(second).isNotEqualTo(first);
        assertThat(cipher.decrypt(first)).isEqualTo(PLAIN_KEY);
        assertThat(cipher.decrypt(second)).isEqualTo(PLAIN_KEY);
    }

    @Test
    void wrongMasterKeyCannotDecrypt() {
        ApiKeyCipher cipher = new ApiKeyCipher(MASTER_KEY);
        String encrypted = cipher.encrypt(PLAIN_KEY);
        ApiKeyCipher wrong = new ApiKeyCipher(OTHER_MASTER_KEY);

        assertThatThrownBy(() -> wrong.decrypt(encrypted))
                .isInstanceOf(AiProviderConfigurationException.class)
                .hasMessageContaining("无法解密")
                .hasMessageNotContaining(PLAIN_KEY);
    }

    @Test
    void missingOrInvalidMasterKeyFailsWithClearMessageWithoutLeakingKey() {
        ApiKeyCipher missing = new ApiKeyCipher("");
        ApiKeyCipher invalid = new ApiKeyCipher(Base64.getEncoder().encodeToString("too-short".getBytes(StandardCharsets.UTF_8)));

        assertThat(missing.isAvailable()).isFalse();
        assertThat(invalid.isAvailable()).isFalse();
        assertThatThrownBy(() -> missing.encrypt(PLAIN_KEY))
                .isInstanceOf(AiProviderConfigurationException.class)
                .hasMessageContaining("AI_CONFIG_MASTER_KEY")
                .hasMessageNotContaining(PLAIN_KEY);
        assertThatThrownBy(invalid::requireAvailable)
                .isInstanceOf(AiProviderConfigurationException.class)
                .hasMessageContaining("32 字节");
    }

    @Test
    void tamperedCiphertextFails() {
        ApiKeyCipher cipher = new ApiKeyCipher(MASTER_KEY);
        String encrypted = cipher.encrypt(PLAIN_KEY);
        byte[] raw = Base64.getDecoder().decode(encrypted);
        raw[raw.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(raw);

        assertThatThrownBy(() -> cipher.decrypt(tampered))
                .isInstanceOf(AiProviderConfigurationException.class)
                .hasMessageContaining("无法解密");
    }
}
