package com.deepinterview.ai.service;

/**
 * 当前用户尚未配置该模型供应商。
 */
public class AiProviderNotFoundException extends RuntimeException {

    public AiProviderNotFoundException(String message) {
        super(message);
    }
}
