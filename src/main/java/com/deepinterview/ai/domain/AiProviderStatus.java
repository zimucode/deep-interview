package com.deepinterview.ai.domain;

/**
 * 个人模型配置的连接测试状态。
 */
public enum AiProviderStatus {

    /** 已保存但尚未测试，或修改后需要重新测试。 */
    UNVERIFIED,

    /** 最近一次测试连接成功。 */
    CONNECTED,

    /** 最近一次测试连接失败。 */
    FAILED
}
