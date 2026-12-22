package com.deepinterview.ai.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 用户级 API Key 的 AES-GCM 加解密。
 *
 * <p>主密钥来自环境变量 AI_CONFIG_MASTER_KEY，要求是 base64 编码的 32 字节。
 * 密文格式为 base64(iv(12 字节) + 密文与认证标签)。构造时只做解析、不抛异常，
 * 这样主密钥缺失时应用仍能启动；真正需要加解密时再返回明确的配置错误。
 */
@Service
public class ApiKeyCipher {

    private static final int KEY_LENGTH_BYTES = 32;

    private static final int IV_LENGTH_BYTES = 12;

    private static final int TAG_LENGTH_BITS = 128;

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private final byte[] key;

    private final String problem;

    private final SecureRandom secureRandom = new SecureRandom();

    public ApiKeyCipher(@Value("${AI_CONFIG_MASTER_KEY:}") String masterKeyBase64) {
        byte[] decoded = null;
        String reason = null;
        if (masterKeyBase64 == null || masterKeyBase64.isBlank()) {
            reason = "服务端尚未配置模型密钥加密主密钥（AI_CONFIG_MASTER_KEY），暂时无法保存或测试用户模型配置";
        } else {
            try {
                decoded = Base64.getDecoder().decode(masterKeyBase64.trim());
                if (decoded.length != KEY_LENGTH_BYTES) {
                    decoded = null;
                    reason = "服务端 AI_CONFIG_MASTER_KEY 格式不正确：需为 32 字节密钥的 Base64 文本";
                }
            } catch (IllegalArgumentException e) {
                reason = "服务端 AI_CONFIG_MASTER_KEY 不是合法的 Base64 文本";
            }
        }
        this.key = decoded;
        this.problem = reason;
    }

    /**
     * 主密钥是否可用（不判断密文本身）。
     */
    public boolean isAvailable() {
        return key != null;
    }

    /**
     * 需要密钥材料之前调用；主密钥缺失或格式错误时抛出配置异常。
     */
    public void requireAvailable() {
        if (key == null) {
            throw new AiProviderConfigurationException(problem);
        }
    }

    /**
     * 加密 API Key，输出 base64(iv + 密文)。
     */
    public String encrypt(String plaintext) {
        requireAvailable();
        if (plaintext == null || plaintext.isEmpty()) {
            throw new IllegalArgumentException("API Key 不能为空");
        }
        byte[] iv = new byte[IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        byte[] plain = plaintext.getBytes(StandardCharsets.UTF_8);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain);
            byte[] output = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, output, 0, iv.length);
            System.arraycopy(encrypted, 0, output, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(output);
        } catch (GeneralSecurityException e) {
            throw new AiProviderConfigurationException("API Key 加密失败，请检查服务端加密配置");
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    /**
     * 解密 API Key。主密钥不匹配或密文损坏时给出统一、脱敏的错误信息。
     */
    public String decrypt(String encryptedText) {
        requireAvailable();
        if (encryptedText == null || encryptedText.isBlank()) {
            throw new AiProviderConfigurationException("已保存的 API Key 为空，请重新填写并保存模型配置");
        }
        byte[] combined;
        try {
            combined = Base64.getDecoder().decode(encryptedText.trim());
        } catch (IllegalArgumentException e) {
            throw new AiProviderConfigurationException("已保存的 API Key 密文格式无效，请重新填写并保存模型配置");
        }
        if (combined.length < IV_LENGTH_BYTES + TAG_LENGTH_BITS / 8) {
            throw new AiProviderConfigurationException("已保存的 API Key 密文不完整，请重新填写并保存模型配置");
        }
        byte[] iv = Arrays.copyOfRange(combined, 0, IV_LENGTH_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(combined, IV_LENGTH_BYTES, combined.length);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new AiProviderConfigurationException(
                    "已保存的 API Key 无法解密：主密钥不匹配或密文已损坏，请重新填写并保存该配置");
        }
    }
}
