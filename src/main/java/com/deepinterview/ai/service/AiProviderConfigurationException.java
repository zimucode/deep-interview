package com.deepinterview.ai.service;

/**
 * 服务端模型接入配置不可用（例如缺少 AI_CONFIG_MASTER_KEY、密文无法解密）。
 *
 * <p>异常信息只描述服务端配置状态，不包含任何 API Key。
 */
public class AiProviderConfigurationException extends RuntimeException {

    public AiProviderConfigurationException(String message) {
        super(message);
    }
}
