package com.deepinterview.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 真实模型联通性测试。只有设置了 AI_API_KEY 环境变量时才会运行，
 * 避免在没有密钥的机器上误调用外部服务。
 */
@SpringBootTest(properties = {
        "app.ai.mode=real",
        "spring.ai.openai.chat.options.temperature=0.2"
})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "AI_API_KEY", matches = ".+")
class SpringAiClientLiveTest {

    @Autowired
    private AiClient aiClient;

    @Autowired
    private ChatClient.Builder chatClientBuilder;

    @Test
    void completesRealCall() {
        AiRequest request = AiRequest.of(
                "你是一个只回复 JSON 的助手。",
                "请输出 {\"ok\":true}",
                AiPurpose.RESUME_PARSE,
                "test.v1");

        AiResponse response = aiClient.complete(request);

        System.out.println("provider=" + response.provider() + " model=" + response.model()
                + " latency=" + response.latencyMs() + "ms"
                + " tokens=" + response.requestTokens() + "/" + response.responseTokens());
        System.out.println("content=" + response.content());

        assertThat(response.content()).isNotBlank();
        assertThat(response.model()).isNotBlank();
    }
}
