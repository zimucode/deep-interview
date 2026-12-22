package com.deepinterview.report.service;

import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.AiPurpose;
import com.deepinterview.ai.AiRequest;
import com.deepinterview.ai.AiResponse;
import com.deepinterview.ai.ModelCallRecorder;
import com.deepinterview.ai.service.AiClientRouter;
import org.springframework.stereotype.Service;

/**
 * 报告模块的模型调用门面：统一走 AiClient，并负责写 model_call。
 *
 * <p>与 interview 模块的 InterviewAgentService 行为一致，只是分属不同业务模块。
 */
@Service
public class ReportAgentService {

    private final AiClientRouter aiClientRouter;
    private final ModelCallRecorder recorder;

    public ReportAgentService(AiClientRouter aiClientRouter, ModelCallRecorder recorder) {
        this.aiClientRouter = aiClientRouter;
        this.recorder = recorder;
    }

    public AiResponse complete(Long userId, Long sessionId, String promptVersion,
                               String systemPrompt, String userPrompt) {
        return complete(userId, sessionId, promptVersion, systemPrompt, userPrompt, null);
    }

    /**
     * @param maxTokens 本次调用的输出上限；null 时用全局默认值
     */
    public AiResponse complete(Long userId, Long sessionId, String promptVersion,
                               String systemPrompt, String userPrompt, Integer maxTokens) {
        AiClient aiClient = aiClientRouter.resolveForUser(userId);
        AiRequest request = new AiRequest(systemPrompt, userPrompt, AiPurpose.REPORT, promptVersion,
                maxTokens, null);
        long start = System.currentTimeMillis();
        try {
            AiResponse response = aiClient.complete(request);
            recorder.recordSuccess(userId, sessionId, request, response);
            return response;
        } catch (RuntimeException e) {
            recorder.recordFailure(userId, sessionId, request, aiClient.providerName(), aiClient.modelName(),
                    System.currentTimeMillis() - start, e.getMessage());
            throw e;
        }
    }

    /**
     * 当前使用的模型名（写进报告，便于回溯）。
     */
    public String modelName(Long userId) {
        return aiClientRouter.resolveForUser(userId).modelName();
    }
}
