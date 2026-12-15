-- DeepInterview v0.1 MySQL 初始化脚本（完整手动建库建表）
-- 适用版本：MySQL 8.0+（推荐 MySQL 8.4 LTS）
-- 用法：在 MySQL 客户端中执行本文件（例如：mysql -uroot -p < sql/init.sql）
-- 说明：
--   1. 本脚本使用 CREATE DATABASE/TABLE IF NOT EXISTS，不会删除已有数据；
--   2. 手动执行本脚本建表后，请设置环境变量 FLYWAY_ENABLED=false，
--      避免应用启动时 Flyway 重复执行建表迁移；
--   3. 也可以只执行 sql/01_create_database.sql，再让应用启动时由 Flyway 自动建表。

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `deepinterview`
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE `deepinterview`;

-- ---------------------------------------------------------------------------
-- 用户中心
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `app_user` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `email` VARCHAR(254) NOT NULL COMMENT '登录邮箱，统一小写',
    `password_hash` VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希',
    `display_name` VARCHAR(100) NULL COMMENT '显示名',
    `bio` VARCHAR(500) NULL COMMENT '个人简介',
    `avatar_file_key` VARCHAR(255) NULL COMMENT '自定义头像文件键；为空表示显示默认文字头像',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_app_user_email` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='本地用户';

-- ---------------------------------------------------------------------------
-- 文件元数据
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `stored_file` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '归属用户',
    `purpose` VARCHAR(20) NOT NULL COMMENT '用途：AVATAR / RESUME',
    `original_name` VARCHAR(255) NOT NULL COMMENT '原始文件名，仅用于展示',
    `storage_key` VARCHAR(255) NOT NULL COMMENT '存储键，随机生成，不含用户输入',
    `content_type` VARCHAR(100) NULL COMMENT '内容类型',
    `size_bytes` BIGINT UNSIGNED NOT NULL COMMENT '文件大小（字节）',
    `sha256` CHAR(64) NULL COMMENT '内容 SHA-256 指纹',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stored_file_storage_key` (`storage_key`),
    KEY `idx_stored_file_user_purpose` (`user_id`, `purpose`),
    CONSTRAINT `fk_stored_file_user` FOREIGN KEY (`user_id`)
        REFERENCES `app_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上传文件元数据';

-- ---------------------------------------------------------------------------
-- 我的简历
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `resume` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '归属用户',
    `name` VARCHAR(100) NOT NULL COMMENT '版本名称',
    `status` VARCHAR(20) NOT NULL DEFAULT 'PARSING' COMMENT 'PARSING / DRAFT / READY / PARSE_FAILED',
    `source_type` VARCHAR(20) NOT NULL COMMENT '来源：PDF / DOCX / TEXT',
    `file_id` BIGINT UNSIGNED NULL COMMENT '关联 stored_file，粘贴文本时为空',
    `raw_text` MEDIUMTEXT NULL COMMENT '提取出的原始文本',
    `draft_json` JSON NULL COMMENT '解析草稿，用户可编辑',
    `confirmed_json` JSON NULL COMMENT '确认后的结构化内容，确认后不再修改',
    `parent_id` BIGINT UNSIGNED NULL COMMENT '来源版本，用于基于已有版本创建新版本',
    `confirmed_at` DATETIME(3) NULL COMMENT '确认时间（UTC）',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    KEY `idx_resume_user_status_updated` (`user_id`, `status`, `updated_at`),
    KEY `idx_resume_file` (`file_id`),
    KEY `idx_resume_parent` (`parent_id`),
    CONSTRAINT `fk_resume_user` FOREIGN KEY (`user_id`)
        REFERENCES `app_user` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_resume_file` FOREIGN KEY (`file_id`)
        REFERENCES `stored_file` (`id`) ON DELETE SET NULL,
    CONSTRAINT `fk_resume_parent` FOREIGN KEY (`parent_id`)
        REFERENCES `resume` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='简历版本';

-- ---------------------------------------------------------------------------
-- 模拟面试
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `interview_session` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '归属用户',
    `resume_id` BIGINT UNSIGNED NULL COMMENT '所选简历版本；删除后置空',
    `resume_snapshot_json` JSON NOT NULL COMMENT '面试开始时的简历内容快照',
    `direction` VARCHAR(50) NOT NULL COMMENT '面试方向，如 JAVA_BACKEND',
    `difficulty` VARCHAR(20) NOT NULL COMMENT '难度：JUNIOR / MIDDLE / SENIOR',
    `duration_minutes` SMALLINT UNSIGNED NULL COMMENT '旧字段：不再按时间限制，保留兼容',
    `status` VARCHAR(30) NOT NULL DEFAULT 'CREATED' COMMENT 'CREATED / PLAN_READY / PLAN_FAILED / IN_PROGRESS / FINISHED / ABORTED',
    `phase` VARCHAR(20) NULL COMMENT 'OPENING / RESUME / TECHNICAL / SCENARIO / CLOSING',
    `budget_json` JSON NOT NULL COMMENT '本场预算（JSON：主问题数、每题追问上限、模型与 token 安全上限）',
    `started_at` DATETIME(3) NULL COMMENT '开始时间（UTC）',
    `ended_at` DATETIME(3) NULL COMMENT '结束时间（UTC）',
    `elapsed_seconds` INT UNSIGNED NULL COMMENT '实际用时（秒），结束时写入',
    `main_asked` SMALLINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '已问主问题数',
    `followup_used` SMALLINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '已用追问数',
    `hint_used` SMALLINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '已用提示数',
    `model_call_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '本场模型调用次数',
    `token_used` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '本场 Token 用量',
    `end_reason` VARCHAR(30) NULL COMMENT '结束原因：QUESTIONS_DONE / USER_ENDED / CONDUCT_END / ERROR',
    `processing` TINYINT NOT NULL DEFAULT 0 COMMENT '轮次互斥标记：0 空闲 / 1 处理中',
    `version` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    KEY `idx_interview_session_user_status_created` (`user_id`, `status`, `created_at`),
    KEY `idx_interview_session_resume` (`resume_id`),
    CONSTRAINT `fk_interview_session_user` FOREIGN KEY (`user_id`)
        REFERENCES `app_user` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_interview_session_resume` FOREIGN KEY (`resume_id`)
        REFERENCES `resume` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='面试会话';

CREATE TABLE IF NOT EXISTS `interview_plan_item` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `session_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话',
    `seq` SMALLINT UNSIGNED NOT NULL COMMENT '计划项顺序',
    `phase` VARCHAR(20) NOT NULL COMMENT '所属阶段',
    `source_type` VARCHAR(30) NOT NULL COMMENT '题目来源：RESUME_PROJECT / TECH_TOPIC / SCENARIO / COMPREHENSIVE',
    `source_ref` VARCHAR(500) NULL COMMENT '来源引用，如简历项目名或技术主题',
    `goal` VARCHAR(1000) NOT NULL COMMENT '考察目标',
    `rubric_json` JSON NOT NULL COMMENT '评分要点与合格门槛',
    `expected_seconds` INT UNSIGNED NOT NULL COMMENT '预计用时（秒）',
    `max_followups` TINYINT UNSIGNED NOT NULL COMMENT '本题最多追问次数',
    `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / ASKED / DONE / SKIPPED',
    `module` VARCHAR(50) NULL COMMENT '题目模块/分类',
    `knowledge_point` VARCHAR(200) NULL COMMENT '知识点',
    `difficulty` TINYINT UNSIGNED NULL COMMENT '该题难度 1~5',
    `allow_follow_up` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许追问',
    `follow_up_pool_json` JSON NULL COMMENT '追问方向池',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_plan_item_session_seq` (`session_id`, `seq`),
    CONSTRAINT `fk_plan_item_session` FOREIGN KEY (`session_id`)
        REFERENCES `interview_session` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='面试计划项';

CREATE TABLE IF NOT EXISTS `interview_turn` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `session_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话',
    `plan_item_id` BIGINT UNSIGNED NULL COMMENT '所属计划项',
    `seq` INT UNSIGNED NOT NULL COMMENT '会话内顺序',
    `role` VARCHAR(20) NOT NULL COMMENT 'INTERVIEWER / CANDIDATE / SYSTEM',
    `turn_type` VARCHAR(20) NOT NULL COMMENT 'OPENING / QUESTION / FOLLOW_UP / HINT / ANSWER / REMINDER / CLOSING',
    `content` MEDIUMTEXT NULL COMMENT '文本内容',
    `client_message_id` VARCHAR(64) NULL COMMENT '客户端幂等键；面试官消息为空',
    `followup_direction` VARCHAR(200) NULL COMMENT '追问选用的方向',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_turn_session_seq` (`session_id`, `seq`),
    UNIQUE KEY `uk_turn_session_client_msg` (`session_id`, `client_message_id`),
    KEY `idx_turn_plan_item` (`plan_item_id`),
    CONSTRAINT `fk_turn_session` FOREIGN KEY (`session_id`)
        REFERENCES `interview_session` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_turn_plan_item` FOREIGN KEY (`plan_item_id`)
        REFERENCES `interview_plan_item` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='面试对话轮次';

-- ---------------------------------------------------------------------------
-- 报告分析
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `turn_evaluation` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `session_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话',
    `turn_id` BIGINT UNSIGNED NOT NULL COMMENT '被评估的候选人轮次',
    `plan_item_id` BIGINT UNSIGNED NULL COMMENT '所属计划项',
    `hit_points_json` JSON NULL COMMENT '命中评分点',
    `missed_points_json` JSON NULL COMMENT '遗漏评分点',
    `evidence_json` JSON NULL COMMENT '证据：轮次序号与原文引用',
    `signals_json` JSON NULL COMMENT '回答信号：跳过、不会、跑题、前后矛盾、缺少证据',
    `suggested_action` VARCHAR(20) NULL COMMENT '模型建议动作：FOLLOW_UP / NEXT / HINT / WRAP_UP / END',
    `followup_intent` VARCHAR(500) NULL COMMENT '建议追问意图',
    `schema_version` VARCHAR(20) NOT NULL COMMENT '评估结构版本',
    `score` TINYINT UNSIGNED NULL COMMENT '模型评分 1~5',
    `action_taken` VARCHAR(20) NULL COMMENT 'Java 控制器最终动作',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (`id`),
    KEY `idx_turn_eval_session_plan` (`session_id`, `plan_item_id`),
    KEY `idx_turn_eval_turn` (`turn_id`),
    UNIQUE KEY `uk_turn_eval_turn` (`turn_id`),
    CONSTRAINT `fk_turn_eval_session` FOREIGN KEY (`session_id`)
        REFERENCES `interview_session` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_turn_eval_turn` FOREIGN KEY (`turn_id`)
        REFERENCES `interview_turn` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_turn_eval_plan_item` FOREIGN KEY (`plan_item_id`)
        REFERENCES `interview_plan_item` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='逐轮评估';

CREATE TABLE IF NOT EXISTS `report` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `session_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '归属用户',
    `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / GENERATING / SUCCEEDED / FAILED',
    `summary` TEXT NULL COMMENT '整体摘要',
    `technical_json` JSON NULL COMMENT '技术能力各维度评分与证据',
    `soft_skill_json` JSON NULL COMMENT '沟通与职业素养观察与证据',
    `per_question_json` JSON NULL COMMENT '逐题分析',
    `improvements_json` JSON NULL COMMENT '优先改进项',
    `completeness_note` VARCHAR(1000) NULL COMMENT '完整性说明',
    `model_name` VARCHAR(100) NULL COMMENT '生成所用模型',
    `prompt_version` VARCHAR(50) NULL COMMENT 'Prompt 版本',
    `error_message` VARCHAR(2000) NULL COMMENT '失败信息',
    `generated_at` DATETIME(3) NULL COMMENT '生成完成时间（UTC）',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_report_session` (`session_id`),
    KEY `idx_report_user_created` (`user_id`, `created_at`),
    CONSTRAINT `fk_report_session` FOREIGN KEY (`session_id`)
        REFERENCES `interview_session` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_report_user` FOREIGN KEY (`user_id`)
        REFERENCES `app_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='面试分析报告';

CREATE TABLE IF NOT EXISTS `report_job` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `session_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话；一场面试只有一个任务',
    `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / RUNNING / SUCCEEDED / FAILED',
    `attempt` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '已尝试次数',
    `max_attempt` TINYINT UNSIGNED NOT NULL DEFAULT 3 COMMENT '最大尝试次数',
    `next_run_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '下次可执行时间（UTC）',
    `locked_at` DATETIME(3) NULL COMMENT '领取时间（UTC）',
    `locked_by` VARCHAR(100) NULL COMMENT '领取任务的实例标识',
    `last_error` VARCHAR(2000) NULL COMMENT '最近一次失败原因',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_report_job_session` (`session_id`),
    KEY `idx_report_job_status_next` (`status`, `next_run_at`),
    CONSTRAINT `fk_report_job_session` FOREIGN KEY (`session_id`)
        REFERENCES `interview_session` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报告生成任务';

-- ---------------------------------------------------------------------------
-- AI 调用记录
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `model_call` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` BIGINT UNSIGNED NULL COMMENT '关联用户',
    `session_id` BIGINT UNSIGNED NULL COMMENT '关联面试会话',
    `purpose` VARCHAR(30) NOT NULL COMMENT '调用角色：RESUME_PARSE / PLAN / INTERVIEWER / EVALUATION / REPORT',
    `provider` VARCHAR(50) NOT NULL COMMENT '模型供应商',
    `model` VARCHAR(100) NOT NULL COMMENT '模型名',
    `prompt_version` VARCHAR(50) NULL COMMENT 'Prompt / 输出结构版本',
    `request_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输入 Token 数',
    `response_tokens` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '输出 Token 数',
    `latency_ms` INT UNSIGNED NULL COMMENT '调用耗时（毫秒）',
    `estimated_cost` DECIMAL(12,6) NULL COMMENT '估算成本',
    `status` VARCHAR(20) NOT NULL COMMENT 'SUCCEEDED / FAILED',
    `error_message` VARCHAR(2000) NULL COMMENT '失败原因',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (`id`),
    KEY `idx_model_call_session_created` (`session_id`, `created_at`),
    KEY `idx_model_call_user_created` (`user_id`, `created_at`),
    CONSTRAINT `fk_model_call_user` FOREIGN KEY (`user_id`)
        REFERENCES `app_user` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='模型调用记录';
