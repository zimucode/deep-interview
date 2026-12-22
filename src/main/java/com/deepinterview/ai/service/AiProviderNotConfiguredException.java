package com.deepinterview.ai.service;

/**
 * 用户没有可用的模型配置：既没有个人默认供应商，也没有应用级可回落 Key。
 */
public class AiProviderNotConfiguredException extends RuntimeException {

    public AiProviderNotConfiguredException(String message) {
        super(message);
    }
}
