package com.deepinterview.interview.service;

import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.AiPurpose;
import com.deepinterview.ai.AiRequest;
import com.deepinterview.ai.AiResponse;
import com.deepinterview.ai.ModelCallRecorder;
import com.deepinterview.ai.service.AiClientRouter;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

/**
 * 面试模块的模型调用门面：统一走 AiClient，并负责写 model_call。
 */
@Service
public class InterviewAgentService {

    private final AiClientRouter aiClientRouter;
    private final ModelCallRecorder recorder;

    public InterviewAgentService(AiClientRouter aiClientRouter, ModelCallRecorder recorder) {
        this.aiClientRouter = aiClientRouter;
        this.recorder = recorder;
    }

    public AiResponse complete(Long userId, Long sessionId, AiPurpose purpose, String promptVersion,
                               String systemPrompt, String userPrompt) {
        AiClient aiClient = aiClientRouter.resolveForUser(userId);
        AiRequest request = AiRequest.of(systemPrompt, userPrompt, purpose, promptVersion);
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

    public AiResponse stream(Long userId, Long sessionId, AiPurpose purpose, String promptVersion,
                             String systemPrompt, String userPrompt, Consumer<String> onDelta) {
        AiClient aiClient = aiClientRouter.resolveForUser(userId);
        AiRequest request = AiRequest.of(systemPrompt, userPrompt, purpose, promptVersion);
        long start = System.currentTimeMillis();
        try {
            AiResponse response = aiClient.stream(request, onDelta);
            recorder.recordSuccess(userId, sessionId, request, response);
            return response;
        } catch (RuntimeException e) {
            recorder.recordFailure(userId, sessionId, request, aiClient.providerName(), aiClient.modelName(),
                    System.currentTimeMillis() - start, e.getMessage());
            throw e;
        }
    }
}
