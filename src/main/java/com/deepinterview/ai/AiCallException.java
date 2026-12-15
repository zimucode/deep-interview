package com.deepinterview.ai;

/**
 * 模型调用失败（网络、鉴权、限流、输出不合法等）。
 */
public class AiCallException extends RuntimeException {

    public AiCallException(String message) {
        super(message);
    }

    public AiCallException(String message, Throwable cause) {
        super(message, cause);
    }
}
