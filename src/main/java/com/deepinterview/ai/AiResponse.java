package com.deepinterview.ai;

/**
 * 一次模型调用的结果。
 *
 * @param content         模型返回的文本
 * @param model           实际使用的模型
 * @param provider        供应商（从 base-url 推断）
 * @param requestTokens   输入 token 数
 * @param responseTokens  输出 token 数
 * @param latencyMs       耗时（毫秒）
 */
public record AiResponse(
        String content,
        String model,
        String provider,
        Integer requestTokens,
        Integer responseTokens,
        long latencyMs) {

    public int totalTokens() {
        return (requestTokens == null ? 0 : requestTokens) + (responseTokens == null ? 0 : responseTokens);
    }
}
