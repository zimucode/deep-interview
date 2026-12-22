package com.deepinterview.ai;

import com.deepinterview.ai.mapper.ModelCallMapper;
import com.deepinterview.ai.model.ModelCall;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 模型调用记录器。统一记录 Token、耗时、状态与错误，便于成本统计与排查。
 */
@Component
public class ModelCallRecorder {

    private static final Logger log = LoggerFactory.getLogger(ModelCallRecorder.class);

    private final ModelCallMapper modelCallMapper;

    public ModelCallRecorder(ModelCallMapper modelCallMapper) {
        this.modelCallMapper = modelCallMapper;
    }

    /**
     * 记录一次成功调用。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccess(Long userId, Long sessionId, AiRequest request, AiResponse response) {
        try {
            modelCallMapper.insert(new ModelCall(null, userId, sessionId, request.purpose().name(),
                    response.provider(), response.model(), request.promptVersion(),
                    tokens(response.requestTokens()), tokens(response.responseTokens()),
                    (int) response.latencyMs(),
                    estimateCost(response), "SUCCEEDED", null, null));
        } catch (RuntimeException e) {
            // 记录失败不能影响主流程
            log.warn("写入模型调用记录失败: {}", e.getMessage());
        }
    }

    /**
     * 记录一次失败调用。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long userId, Long sessionId, AiRequest request, String provider, String model,
                              long latencyMs, String errorMessage) {
        try {
            modelCallMapper.insert(new ModelCall(null, userId, sessionId, request.purpose().name(),
                    provider, model, request.promptVersion(), 0, 0, (int) latencyMs,
                    null, "FAILED", truncate(errorMessage), null));
        } catch (RuntimeException e) {
            log.warn("写入模型调用记录失败: {}", e.getMessage());
        }
    }

    /** token 数列 NOT NULL：供应商未返回 usage 或调用失败时记 0。 */
    private static int tokens(Integer value) {
        return value == null ? 0 : value;
    }

    /**
     * 粗略估算成本：按每百万 token 固定单价计算，方便看相对量级。
     */
    private BigDecimal estimateCost(AiResponse response) {
        int tokens = response.totalTokens();
        if (tokens <= 0) {
            return null;
        }
        return BigDecimal.valueOf(tokens).multiply(BigDecimal.valueOf(0.000002)).setScale(6, java.math.RoundingMode.HALF_UP);
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 2000 ? message.substring(0, 2000) : message;
    }
}
