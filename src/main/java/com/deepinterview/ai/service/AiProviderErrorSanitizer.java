package com.deepinterview.ai.service;

import java.util.regex.Pattern;

/**
 * 模型接入相关错误信息的脱敏。
 *
 * <p>只保留可供用户排查的简短摘要：去掉配置中的 API Key、Bearer 凭据与常见 Key 形态，
 * 压成单行并限制长度。调用日志、model_call 与响应都使用这里的结果。
 */
public final class AiProviderErrorSanitizer {

    private static final int MAX_LENGTH = 300;

    private static final Pattern BEARER = Pattern.compile("(?i)(bearer\\s+)[^\\s,;\"']+");

    private static final Pattern KEY_VALUE = Pattern.compile(
            "(?i)(api[-_]?key|authorization|x-api-key)\\s*[:=]\\s*[^\\s,;\"']+");

    private static final Pattern KEY_LIKE = Pattern.compile("(?i)sk-[A-Za-z0-9_\\-]{6,}");

    private AiProviderErrorSanitizer() {
    }

    public static String sanitize(String message, String secret) {
        if (message == null || message.isBlank()) {
            return "模型服务调用失败";
        }
        String result = message;
        if (secret != null && !secret.isEmpty()) {
            result = result.replace(secret, "***");
        }
        result = BEARER.matcher(result).replaceAll("$1***");
        result = KEY_VALUE.matcher(result).replaceAll("$1=***");
        result = KEY_LIKE.matcher(result).replaceAll("sk-***");
        result = result.replaceAll("[\\r\\n\\t]+", " ").trim();
        if (result.isEmpty()) {
            return "模型服务调用失败";
        }
        return result.length() > MAX_LENGTH ? result.substring(0, MAX_LENGTH) + "…" : result;
    }
}
