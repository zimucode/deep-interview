package com.deepinterview.ai.service;

/**
 * 模型接入配置的请求参数不合法。
 */
public class AiProviderValidationException extends RuntimeException {

    public AiProviderValidationException(String message) {
        super(message);
    }
}
