package com.deepinterview.ai;

import java.util.function.Consumer;

/**
 * 模型适配层。业务层只依赖这个接口，Spring AI 只出现在实现里。
 *
 * <p>实现有两类：真实调用（{@link SpringAiClient}）与 Mock（{@link MockAiClient}），
 * 通过配置 {@code app.ai.mode} 切换。
 */
public interface AiClient {

    /**
     * 执行一次对话补全，返回原始文本。
     */
    AiResponse complete(AiRequest request);

    /**
     * 流式对话补全：阻塞直到流结束，增量文本通过 onDelta 回调交给调用方；
     * 返回值是完整文本与最终 token 用量（实现取不到用量时可为 null）。
     */
    AiResponse stream(AiRequest request, Consumer<String> onDelta);

    /**
     * 当前使用的模型名。
     */
    String modelName();

    /**
     * 当前供应商名。
     */
    String providerName();
}
