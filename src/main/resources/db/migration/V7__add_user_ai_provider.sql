-- V7：个人模型接入（多供应商）。
--
-- 每个用户在每个供应商下至多保留一条配置；API Key 只保存 AES-GCM 加密后的
-- base64(iv + 密文)，不保存明文。is_active 表示该用户当前的默认供应商，唯一性
-- 由服务层在事务内加用户行锁后维护。

CREATE TABLE IF NOT EXISTS `user_ai_provider` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户',
    `provider` VARCHAR(50) NOT NULL COMMENT 'DEEPSEEK/QWEN/OPENAI/KIMI/GLM/MINIMAX/MIMO/CUSTOM',
    `base_url` VARCHAR(500) NOT NULL COMMENT 'OpenAI 兼容接口地址',
    `model` VARCHAR(100) NOT NULL COMMENT '模型名',
    `encrypted_api_key` TEXT NOT NULL COMMENT 'AES-GCM，base64(iv+密文)',
    `status` VARCHAR(20) NOT NULL DEFAULT 'UNVERIFIED' COMMENT 'UNVERIFIED / CONNECTED / FAILED',
    `last_tested_at` DATETIME(3) NULL COMMENT '最近一次测试连接时间（UTC）',
    `is_active` TINYINT NOT NULL DEFAULT 0 COMMENT '默认供应商，每用户至多一个',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_ai_provider` (`user_id`, `provider`),
    CONSTRAINT `fk_user_ai_provider_user` FOREIGN KEY (`user_id`)
        REFERENCES `app_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户个人模型接入配置';
