package com.deepinterview.ai;

/**
 * 一次模型调用的请求。
 *
 * @param systemPrompt 系统提示：角色、规则与输出结构，由服务端控制
 * @param userPrompt   用户提示：包含作为「数据」传入的简历内容
 * @param purpose      调用用途，用于记录与统计
 * @param promptVersion Prompt / 输出结构版本，便于回溯与回归
 * @param maxTokens    最大输出 token
 * @param temperature  采样温度
 */
public record AiRequest(
        String systemPrompt,
        String userPrompt,
        AiPurpose purpose,
        String promptVersion,
        Integer maxTokens,
        Double temperature) {

    public AiRequest {
        purpose = purpose == null ? AiPurpose.RESUME_PARSE : purpose;
    }

    public static AiRequest of(String systemPrompt, String userPrompt, AiPurpose purpose, String promptVersion) {
        return new AiRequest(systemPrompt, userPrompt, purpose, promptVersion, null, null);
    }
}
