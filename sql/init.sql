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
    `skill_tree_id` BIGINT UNSIGNED NULL COMMENT '本场面试使用的知识树；删除后置空',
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
    `knowledge_node_id` BIGINT UNSIGNED NULL COMMENT '主问题绑定的知识点；删除后置空',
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

CREATE TABLE IF NOT EXISTS `report_job_step` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `session_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话',
    `step_key` VARCHAR(64) NOT NULL COMMENT '步骤标识：question:{seq} / summary',
    `status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / RUNNING / SUCCEEDED / FAILED',
    `attempt` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '已尝试次数',
    `result_json` JSON NULL COMMENT '通过校验的单元结果',
    `error_message` VARCHAR(2000) NULL COMMENT '最近一次失败原因',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_report_job_step` (`session_id`, `step_key`),
    KEY `idx_report_job_step_session` (`session_id`, `status`),
    CONSTRAINT `fk_report_job_step_session` FOREIGN KEY (`session_id`)
        REFERENCES `interview_session` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报告生成步骤（逐题与汇总）';

-- ---------------------------------------------------------------------------
-- 个人模型接入
-- ---------------------------------------------------------------------------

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

-- V8：岗位知识树（skill_tree / knowledge_node）与内置 Java 后端树种子。
--
-- 固定表固定列：岗位差异放在节点树 + attrs_json 动态字段，不运行时建表。
-- 叶子节点（LEAF）才是可考察知识点；CATEGORY 为模块分组。
-- code 在树内唯一，是跨版本沿用的稳定编码（掌握度聚合键）。
-- 内置树 user_id 为 NULL，全局可见、不可编辑；用户生成的树归个人。

CREATE TABLE IF NOT EXISTS `skill_tree` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` BIGINT UNSIGNED NULL COMMENT '空=内置/全局',
    `direction` VARCHAR(50) NOT NULL COMMENT '岗位方向编码，如 JAVA_BACKEND',
    `level` VARCHAR(20) NOT NULL COMMENT '级别，如 GENERAL/JUNIOR/SENIOR',
    `name` VARCHAR(100) NOT NULL COMMENT '树名称',
    `schema_json` JSON NOT NULL COMMENT '动态字段定义（attrs 字段清单）',
    `source` VARCHAR(20) NOT NULL COMMENT 'BUILTIN / AI_GENERATED / IMPORT',
    `status` VARCHAR(20) NOT NULL COMMENT 'GENERATING / DRAFT / ACTIVE / DISABLED',
    `version` INT UNSIGNED NOT NULL DEFAULT 1 COMMENT '版本号',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    KEY `idx_skill_tree_user` (`user_id`),
    CONSTRAINT `fk_skill_tree_user` FOREIGN KEY (`user_id`)
        REFERENCES `app_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='岗位知识树';

CREATE TABLE IF NOT EXISTS `knowledge_node` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `tree_id` BIGINT UNSIGNED NOT NULL COMMENT '所属树',
    `parent_id` BIGINT UNSIGNED NULL COMMENT '父节点，空=根',
    `code` VARCHAR(100) NOT NULL COMMENT '树内唯一稳定编码',
    `name` VARCHAR(200) NOT NULL COMMENT '节点名称',
    `aliases_json` JSON NULL COMMENT '别名数组',
    `node_type` VARCHAR(20) NOT NULL COMMENT 'CATEGORY / LEAF',
    `attrs_json` JSON NULL COMMENT '动态字段（核心要点/常见考法等）',
    `sort_order` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '同级排序',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_knowledge_node_tree_code` (`tree_id`, `code`),
    KEY `idx_knowledge_node_parent` (`parent_id`),
    CONSTRAINT `fk_knowledge_node_tree` FOREIGN KEY (`tree_id`)
        REFERENCES `skill_tree` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_knowledge_node_parent` FOREIGN KEY (`parent_id`)
        REFERENCES `knowledge_node` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识树节点';

-- ---------------------------------------------------------------------------
-- 内置 Java 后端技能树种子（SEED-BEGIN）
-- 显式 ID：树=1；模块=1~12；知识点按模块百位段分配，便于阅读与后续回填。
-- attrs_json 目前含 corePoints（核心要点）；commonQuestions（常见考法）后续补充。
-- ---------------------------------------------------------------------------

INSERT INTO `skill_tree` (`id`, `user_id`, `direction`, `level`, `name`, `schema_json`, `source`, `status`, `version`)
VALUES (1, NULL, 'JAVA_BACKEND', 'GENERAL', 'Java 后端开发',
        '{"attrFields":[{"key":"corePoints","label":"核心要点","type":"list"},{"key":"commonQuestions","label":"常见考法","type":"list"}]}',
        'BUILTIN', 'ACTIVE', 1);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(1,  1, NULL, 'JAVA_BASIC',   'Java 基础',           NULL, 'CATEGORY', NULL, 1),
(2,  1, NULL, 'COLLECTION',   '集合',                NULL, 'CATEGORY', NULL, 2),
(3,  1, NULL, 'CONCURRENCY',  '并发编程',            NULL, 'CATEGORY', NULL, 3),
(4,  1, NULL, 'JVM',          'JVM',                 NULL, 'CATEGORY', NULL, 4),
(5,  1, NULL, 'SPRING',       'Spring 生态',         NULL, 'CATEGORY', NULL, 5),
(6,  1, NULL, 'MYSQL',        'MySQL',               NULL, 'CATEGORY', NULL, 6),
(7,  1, NULL, 'REDIS',        'Redis',               NULL, 'CATEGORY', NULL, 7),
(8,  1, NULL, 'MQ',           '消息队列',            NULL, 'CATEGORY', NULL, 8),
(9,  1, NULL, 'DISTRIBUTED',  '分布式',              NULL, 'CATEGORY', NULL, 9),
(10, 1, NULL, 'NETWORK',      '计算机网络',          NULL, 'CATEGORY', NULL, 10),
(11, 1, NULL, 'OS',           '操作系统',            NULL, 'CATEGORY', NULL, 11),
(12, 1, NULL, 'DESIGN',       '设计模式与系统设计',  NULL, 'CATEGORY', NULL, 12);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(101, 1, 1, 'JAVA_BASIC.OOP', '面向对象三大特性', NULL, 'LEAF', '{"corePoints":["封装隐藏实现细节","继承实现复用与扩展","多态：父类引用指向子类对象，运行时绑定"]}', 1),
(102, 1, 1, 'JAVA_BASIC.INTERFACE_ABSTRACT', '接口与抽象类', NULL, 'LEAF', '{"corePoints":["接口定义行为契约，可多实现","抽象类可含状态与构造方法","Java 8 默认方法与接口演进"]}', 2),
(103, 1, 1, 'JAVA_BASIC.EXCEPTION', '异常体系与处理', NULL, 'LEAF', '{"corePoints":["受检与非受检异常的区别","try-with-resources 与异常链","不吞异常、不用异常控制流程"]}', 3),
(104, 1, 1, 'JAVA_BASIC.GENERICS', '泛型与类型擦除', NULL, 'LEAF', '{"corePoints":["编译期类型检查","类型擦除与桥方法","通配符 extends/super 与 PECS"]}', 4),
(105, 1, 1, 'JAVA_BASIC.REFLECTION', '反射机制', NULL, 'LEAF', '{"corePoints":["运行时获取类结构并调用","性能开销与 setAccessible","在 Spring 等框架中的应用"]}', 5),
(106, 1, 1, 'JAVA_BASIC.ANNOTATION', '注解与原理', NULL, 'LEAF', '{"corePoints":["保留策略 SOURCE/CLASS/RUNTIME","元注解与自定义注解","反射读取运行时注解"]}', 6),
(107, 1, 1, 'JAVA_BASIC.STRING', 'String 与不可变性', NULL, 'LEAF', '{"corePoints":["不可变设计与字符串常量池","StringBuilder 与 StringBuffer","intern 与拼接优化"]}', 7),
(108, 1, 1, 'JAVA_BASIC.JAVA8', 'Lambda 与 Stream', NULL, 'LEAF', '{"corePoints":["Lambda 与函数式接口","中间操作惰性求值、终端操作触发","Optional 避免空指针"]}', 8),
(109, 1, 1, 'JAVA_BASIC.EQUALS_HASHCODE', 'equals 与 hashCode 契约', NULL, 'LEAF', '{"corePoints":["equals 自反对称传递一致","相等对象 hashCode 必须相等","违反契约对哈希容器的影响"]}', 9),
(110, 1, 1, 'JAVA_BASIC.COPY', '深拷贝与浅拷贝', NULL, 'LEAF', '{"corePoints":["浅拷贝只复制引用","深拷贝递归复制对象图","序列化与 clone 实现方式"]}', 10);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(201, 1, 2, 'COLLECTION.FRAMEWORK', '集合框架体系', NULL, 'LEAF', '{"corePoints":["Collection 与 Map 两大体系","List/Set/Queue 特性对比","常用实现类的选型"]}', 1),
(202, 1, 2, 'COLLECTION.ARRAYLIST', 'ArrayList 原理与扩容', NULL, 'LEAF', '{"corePoints":["数组存储，随机访问 O(1)","1.5 倍扩容与数组拷贝","线程不安全与 fail-fast"]}', 2),
(203, 1, 2, 'COLLECTION.LINKEDLIST', 'LinkedList 原理', NULL, 'LEAF', '{"corePoints":["双向链表结构","头尾操作 O(1)、随机访问 O(n)","同时实现 Deque 可作队列"]}', 3),
(204, 1, 2, 'COLLECTION.HASHMAP', 'HashMap 原理与扩容', '["哈希表"]', 'LEAF', '{"corePoints":["数组+链表+红黑树","哈希扰动与下标计算","2 倍扩容、树化阈值 8、负载因子 0.75"]}', 4),
(205, 1, 2, 'COLLECTION.CONCURRENT_HASHMAP', 'ConcurrentHashMap 原理', NULL, 'LEAF', '{"corePoints":["JDK8 CAS+synchronized 分段思路","读操作无锁","baseCount+CounterCell 计数"]}', 5),
(206, 1, 2, 'COLLECTION.SET', 'HashSet 与 TreeSet', NULL, 'LEAF', '{"corePoints":["HashSet 基于 HashMap","TreeSet 红黑树有序","LinkedHashSet 保持插入序"]}', 6),
(207, 1, 2, 'COLLECTION.ITERATOR', '迭代器与 fail-fast', NULL, 'LEAF', '{"corePoints":["迭代器统一遍历方式","modCount 与快速失败","用迭代器 remove 避免并发修改异常"]}', 7),
(208, 1, 2, 'COLLECTION.COPY_ON_WRITE', 'CopyOnWriteArrayList', NULL, 'LEAF', '{"corePoints":["写时复制、读无锁","适合读多写少","迭代器弱一致性"]}', 8);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(301, 1, 3, 'CONCURRENCY.THREAD_LIFECYCLE', '线程生命周期与状态', NULL, 'LEAF', '{"corePoints":["六种线程状态及转换","sleep/wait/yield 区别","中断机制与中断标志"]}', 1),
(302, 1, 3, 'CONCURRENCY.SYNCHRONIZED', 'synchronized 与锁升级', NULL, 'LEAF', '{"corePoints":["对象头 Mark Word","偏向锁→轻量级锁→重量级锁","monitor 进入退出机制"]}', 2),
(303, 1, 3, 'CONCURRENCY.VOLATILE', 'volatile 与可见性', NULL, 'LEAF', '{"corePoints":["可见性与 happens-before","禁止指令重排","不保证原子性"]}', 3),
(304, 1, 3, 'CONCURRENCY.CAS', 'CAS 与原子类', NULL, 'LEAF', '{"corePoints":["比较并交换原子指令","ABA 问题与版本号解决","自旋开销与 LongAdder"]}', 4),
(305, 1, 3, 'CONCURRENCY.AQS', 'AQS 原理', NULL, 'LEAF', '{"corePoints":["state 与 CLH 等待队列","独占与共享模式","ReentrantLock/Semaphore 的基础"]}', 5),
(306, 1, 3, 'CONCURRENCY.LOCK', 'ReentrantLock 与 Condition', NULL, 'LEAF', '{"corePoints":["与 synchronized 的对比","公平锁与非公平锁","Condition 精确唤醒"]}', 6),
(307, 1, 3, 'CONCURRENCY.THREAD_POOL', '线程池原理与参数', NULL, 'LEAF', '{"corePoints":["核心参数与任务执行流程","四种拒绝策略","Executors 工厂方法的隐患"]}', 7),
(308, 1, 3, 'CONCURRENCY.THREADLOCAL', 'ThreadLocal 与内存泄漏', NULL, 'LEAF', '{"corePoints":["线程本地变量表","弱引用 key 与泄漏成因","用完 remove、线程池场景注意"]}', 8),
(309, 1, 3, 'CONCURRENCY.DEADLOCK', '死锁与排查', NULL, 'LEAF', '{"corePoints":["四个必要条件","jstack/arthas 定位","按序加锁等预防手段"]}', 9),
(310, 1, 3, 'CONCURRENCY.TOOLS', '并发工具类', NULL, 'LEAF', '{"corePoints":["CountDownLatch 一次性计数","CyclicBarrier 可复用屏障","Semaphore 限流"]}', 10);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(401, 1, 4, 'JVM.MEMORY', '运行时数据区', NULL, 'LEAF', '{"corePoints":["堆/栈/方法区/程序计数器","元空间替代永久代","直接内存与溢出场景"]}', 1),
(402, 1, 4, 'JVM.CLASSLOADER', '类加载与双亲委派', NULL, 'LEAF', '{"corePoints":["加载-链接-初始化","双亲委派模型","SPI/Tomcat 打破委派"]}', 2),
(403, 1, 4, 'JVM.GC_ALGORITHM', '垃圾回收算法', NULL, 'LEAF', '{"corePoints":["标记清除/标记复制/标记整理","分代收集假说","STW 与安全点"]}', 3),
(404, 1, 4, 'JVM.GC_COLLECTORS', '常见垃圾收集器', NULL, 'LEAF', '{"corePoints":["CMS 并发与浮动垃圾","G1 分区与停顿预测","ZGC 着色指针与读屏障"]}', 4),
(405, 1, 4, 'JVM.OOM', 'OOM 排查与参数', NULL, 'LEAF', '{"corePoints":["常见 OOM 类型","堆 dump 与 MAT 分析","-Xmx 与 HeapDumpOnOutOfMemoryError"]}', 5),
(406, 1, 4, 'JVM.JMM', 'Java 内存模型', NULL, 'LEAF', '{"corePoints":["主内存与工作内存","happens-before 规则","重排序与内存屏障"]}', 6),
(407, 1, 4, 'JVM.BYTECODE', '字节码与类文件', NULL, 'LEAF', '{"corePoints":["类文件结构","常见指令集","javap 与 ASM"]}', 7),
(408, 1, 4, 'JVM.JIT', 'JIT 与逃逸分析', NULL, 'LEAF', '{"corePoints":["热点探测与分层编译","方法内联与逃逸分析","标量替换与锁消除"]}', 8);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(501, 1, 5, 'SPRING.IOC', 'IoC 与依赖注入', NULL, 'LEAF', '{"corePoints":["控制反转思想","三种注入方式","BeanFactory 与 ApplicationContext"]}', 1),
(502, 1, 5, 'SPRING.BEAN_LIFECYCLE', 'Bean 生命周期', NULL, 'LEAF', '{"corePoints":["实例化-属性注入-初始化-销毁","BeanPostProcessor 扩展点","Aware 回调与初始化方法"]}', 2),
(503, 1, 5, 'SPRING.AOP', 'AOP 与动态代理', NULL, 'LEAF', '{"corePoints":["JDK 代理与 CGLIB","切面织入时机","自调用失效场景"]}', 3),
(504, 1, 5, 'SPRING.TRANSACTION', '事务原理与失效', NULL, 'LEAF', '{"corePoints":["传播行为 REQUIRED/REQUIRES_NEW","自调用/非 public/异常被吞等失效场景","隔离级别与回滚规则"]}', 4),
(505, 1, 5, 'SPRING.CIRCULAR_DEPENDENCY', '循环依赖与三级缓存', NULL, 'LEAF', '{"corePoints":["三级缓存结构","第三级缓存与 AOP 代理","构造器注入无法解决"]}', 5),
(506, 1, 5, 'SPRING.MVC', 'Spring MVC 请求流程', NULL, 'LEAF', '{"corePoints":["DispatcherServlet 处理流程","参数解析器与返回值处理","拦截器与过滤器区别"]}', 6),
(507, 1, 5, 'SPRING.AUTO_CONFIG', 'Spring Boot 自动装配', NULL, 'LEAF', '{"corePoints":["@EnableAutoConfiguration 与 SPI","条件注解","starter 机制"]}', 7),
(508, 1, 5, 'SPRING.PATTERNS', 'Spring 中的设计模式', NULL, 'LEAF', '{"corePoints":["工厂：BeanFactory","代理：AOP","模板：JdbcTemplate、观察者：事件"]}', 8);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(601, 1, 6, 'MYSQL.INDEX_STRUCTURE', '索引数据结构', '["B+树"]', 'LEAF', '{"corePoints":["B+ 树与 B 树区别","叶子节点链表利于范围查询","树高与磁盘 IO 次数"]}', 1),
(602, 1, 6, 'MYSQL.INDEX_TYPES', '聚簇索引与二级索引', NULL, 'LEAF', '{"corePoints":["聚簇索引叶子存整行","二级索引回表与覆盖索引","最左前缀原则"]}', 2),
(603, 1, 6, 'MYSQL.TRANSACTION', '事务与隔离级别', NULL, 'LEAF', '{"corePoints":["ACID 特性","四种隔离级别与并发问题","MVCC 与锁的配合"]}', 3),
(604, 1, 6, 'MYSQL.MVCC', 'MVCC 原理', NULL, 'LEAF', '{"corePoints":["隐藏列与 undo 版本链","ReadView 可见性判断","RC 与 RR 生成 ReadView 时机"]}', 4),
(605, 1, 6, 'MYSQL.LOCK', '锁机制', NULL, 'LEAF', '{"corePoints":["行锁/间隙锁/临键锁","意向锁的作用","RR 下加锁规则分析"]}', 5),
(606, 1, 6, 'MYSQL.SQL_OPTIMIZATION', 'SQL 优化与执行计划', NULL, 'LEAF', '{"corePoints":["EXPLAIN 关键字段","索引失效场景","深分页与 join 优化"]}', 6),
(607, 1, 6, 'MYSQL.LOG', 'redo/undo/binlog', NULL, 'LEAF', '{"corePoints":["redo 保证持久性 WAL","undo 保证原子性与 MVCC","binlog 与两阶段提交"]}', 7),
(608, 1, 6, 'MYSQL.REPLICATION', '主从复制与高可用', NULL, 'LEAF', '{"corePoints":["异步与半同步复制","主从延迟与并行复制","读写分离与故障转移"]}', 8),
(609, 1, 6, 'MYSQL.SHARDING', '分库分表', NULL, 'LEAF', '{"corePoints":["垂直与水平拆分","分片键选择与跨片查询","扩容迁移方案"]}', 9);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(701, 1, 7, 'REDIS.DATA_TYPES', '数据结构与场景', NULL, 'LEAF', '{"corePoints":["五种基本类型与典型场景","zset 排行榜实现","Bitmap/HyperLogLog 统计"]}', 1),
(702, 1, 7, 'REDIS.PERSISTENCE', '持久化 RDB/AOF', NULL, 'LEAF', '{"corePoints":["RDB 快照与 fork","AOF 重写与刷盘策略","混合持久化"]}', 2),
(703, 1, 7, 'REDIS.CACHE_PROBLEMS', '穿透/击穿/雪崩', NULL, 'LEAF', '{"corePoints":["穿透：布隆过滤器/空值缓存","击穿：互斥锁/逻辑过期","雪崩：过期时间打散"]}', 3),
(704, 1, 7, 'REDIS.CONSISTENCY', '缓存一致性', NULL, 'LEAF', '{"corePoints":["Cache-Aside 模式","延迟双删","订阅 binlog 异步更新"]}', 4),
(705, 1, 7, 'REDIS.DISTRIBUTED_LOCK', 'Redis 分布式锁', NULL, 'LEAF', '{"corePoints":["SET NX EX 原子加锁","Redisson 看门狗续期","RedLock 争议"]}', 5),
(706, 1, 7, 'REDIS.EVICTION', '过期与内存淘汰', NULL, 'LEAF', '{"corePoints":["惰性删除+定期删除","八种淘汰策略","近似 LRU/LFU"]}', 6),
(707, 1, 7, 'REDIS.CLUSTER', '集群与主从', NULL, 'LEAF', '{"corePoints":["主从复制与哨兵","Cluster 16384 槽","MOVED/ASK 重定向"]}', 7),
(708, 1, 7, 'REDIS.INTERNAL', '底层数据结构', NULL, 'LEAF', '{"corePoints":["SDS 动态字符串","跳表与红黑树取舍","压缩列表与 listpack"]}', 8);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(801, 1, 8, 'MQ.ROLE', '消息队列作用与选型', NULL, 'LEAF', '{"corePoints":["解耦/异步/削峰","引入后的一致性与复杂度代价","主流 MQ 选型维度"]}', 1),
(802, 1, 8, 'MQ.KAFKA', 'Kafka 架构与高吞吐', NULL, 'LEAF', '{"corePoints":["分区与副本 ISR","顺序写盘与零拷贝","高吞吐设计要点"]}', 2),
(803, 1, 8, 'MQ.RELIABILITY', '消息可靠性', NULL, 'LEAF', '{"corePoints":["生产端 acks 机制","broker 副本与刷盘","消费端手动提交位移"]}', 3),
(804, 1, 8, 'MQ.ORDER', '顺序消息', NULL, 'LEAF', '{"corePoints":["全局有序与分区有序","单分区单消费者","顺序与吞吐的权衡"]}', 4),
(805, 1, 8, 'MQ.IDEMPOTENT', '重复消费与幂等', NULL, 'LEAF', '{"corePoints":["唯一 ID+去重表","业务状态机幂等","exactly-once 语义边界"]}', 5),
(806, 1, 8, 'MQ.BACKLOG', '消息堆积处理', NULL, 'LEAF', '{"corePoints":["紧急扩容消费者","非核心链路降级","定位消费瓶颈"]}', 6),
(807, 1, 8, 'MQ.COMPARE', '主流 MQ 对比', NULL, 'LEAF', '{"corePoints":["Kafka/RocketMQ/RabbitMQ","吞吐/延迟/功能对比","按业务场景选型"]}', 7);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(901, 1, 9, 'DISTRIBUTED.CAP', 'CAP 与 BASE', NULL, 'LEAF', '{"corePoints":["一致性/可用性/分区容错","BASE 理论","CP 与 AP 的取舍"]}', 1),
(902, 1, 9, 'DISTRIBUTED.TRANSACTION', '分布式事务', NULL, 'LEAF', '{"corePoints":["2PC 阻塞问题","TCC 三阶段","Saga 补偿与本地消息表"]}', 2),
(903, 1, 9, 'DISTRIBUTED.ID', '分布式 ID', NULL, 'LEAF', '{"corePoints":["UUID 的缺点","雪花算法与时钟回拨","号段模式"]}', 3),
(904, 1, 9, 'DISTRIBUTED.LOCK', '分布式锁实现对比', NULL, 'LEAF', '{"corePoints":["Redis 与 ZooKeeper 实现","临时顺序节点","fencing token"]}', 4),
(905, 1, 9, 'DISTRIBUTED.REGISTRY', '服务注册与发现', NULL, 'LEAF', '{"corePoints":["临时节点与健康检查","Nacos/Eureka/ZK 对比","CAP 取舍"]}', 5),
(906, 1, 9, 'DISTRIBUTED.LOAD_BALANCE', '负载均衡算法', NULL, 'LEAF', '{"corePoints":["轮询/加权/一致性哈希","虚拟节点","最少连接"]}', 6),
(907, 1, 9, 'DISTRIBUTED.RESILIENCE', '限流/熔断/降级', NULL, 'LEAF', '{"corePoints":["计数器/滑动窗口/令牌桶/漏桶","熔断三状态","降级策略"]}', 7),
(908, 1, 9, 'DISTRIBUTED.RPC', 'RPC 原理', NULL, 'LEAF', '{"corePoints":["动态代理与序列化","Netty 通信模型","与 HTTP 的关系"]}', 8);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(1001, 1, 10, 'NETWORK.MODEL', 'OSI 与 TCP/IP 模型', NULL, 'LEAF', '{"corePoints":["七层与四层模型","封装与解封装","各层典型协议与设备"]}', 1),
(1002, 1, 10, 'NETWORK.TCP', '三次握手四次挥手', NULL, 'LEAF', '{"corePoints":["三次握手防历史连接","四次挥手与 TIME_WAIT","SYN flood 攻击"]}', 2),
(1003, 1, 10, 'NETWORK.RELIABILITY', 'TCP 可靠性机制', NULL, 'LEAF', '{"corePoints":["序号确认与超时重传","快速重传","滑动窗口与拥塞控制四算法"]}', 3),
(1004, 1, 10, 'NETWORK.HTTP', 'HTTP 与 HTTPS', NULL, 'LEAF', '{"corePoints":["TLS 握手过程","对称+非对称混合加密","证书链校验"]}', 4),
(1005, 1, 10, 'NETWORK.HTTP_VERSIONS', 'HTTP 版本演进', NULL, 'LEAF', '{"corePoints":["1.1 长连接与队头阻塞","2 多路复用与头部压缩","3 QUIC 基于 UDP"]}', 5),
(1006, 1, 10, 'NETWORK.AUTH', 'Cookie/Session/Token', NULL, 'LEAF', '{"corePoints":["Cookie 属性与安全标记","Session 集群问题","JWT 结构与刷新"]}', 6),
(1007, 1, 10, 'NETWORK.DNS', 'DNS 解析过程', NULL, 'LEAF', '{"corePoints":["递归与迭代查询","缓存层次","DNS 劫持与 HTTPDNS"]}', 7),
(1008, 1, 10, 'NETWORK.SECURITY', '常见 Web 攻击', NULL, 'LEAF', '{"corePoints":["XSS 类型与输出转义","CSRF token 与 SameSite","SQL 注入与预编译"]}', 8);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(1101, 1, 11, 'OS.PROCESS_THREAD', '进程与线程', NULL, 'LEAF', '{"corePoints":["进程是资源分配单位","线程是调度单位","上下文切换开销"]}', 1),
(1102, 1, 11, 'OS.IPC', '进程间通信', NULL, 'LEAF', '{"corePoints":["管道/消息队列/共享内存/socket","共享内存需配合同步","各方式适用场景"]}', 2),
(1103, 1, 11, 'OS.DEADLOCK', '死锁与银行家算法', NULL, 'LEAF', '{"corePoints":["四个必要条件","银行家算法安全性检查","预防与避免的区别"]}', 3),
(1104, 1, 11, 'OS.VIRTUAL_MEMORY', '虚拟内存与分页', NULL, 'LEAF', '{"corePoints":["页表与 MMU","TLB 加速","缺页中断流程"]}', 4),
(1105, 1, 11, 'OS.PAGE_REPLACEMENT', '页面置换算法', NULL, 'LEAF', '{"corePoints":["OPT/FIFO/LRU/Clock","Belady 异常","LRU 的实现"]}', 5),
(1106, 1, 11, 'OS.IO_MODEL', 'IO 模型', NULL, 'LEAF', '{"corePoints":["BIO/NIO/AIO","select/poll/epoll 区别","Reactor 模式"]}', 6),
(1107, 1, 11, 'OS.SYSCALL', '用户态内核态与系统调用', NULL, 'LEAF', '{"corePoints":["用户态与内核态切换","trap 指令","系统调用表"]}', 7),
(1108, 1, 11, 'OS.FILESYSTEM', '文件系统', NULL, 'LEAF', '{"corePoints":["inode 与目录项","硬链接与软链接","页缓存与写回"]}', 8);

INSERT INTO `knowledge_node` (`id`, `tree_id`, `parent_id`, `code`, `name`, `aliases_json`, `node_type`, `attrs_json`, `sort_order`) VALUES
(1201, 1, 12, 'DESIGN.SINGLETON', '单例模式', NULL, 'LEAF', '{"corePoints":["饿汉与懒汉","双重检查锁与 volatile","枚举与静态内部类写法"]}', 1),
(1202, 1, 12, 'DESIGN.FACTORY', '工厂与抽象工厂', NULL, 'LEAF', '{"corePoints":["简单工厂/工厂方法/抽象工厂","创建与使用解耦","Spring BeanFactory 体现"]}', 2),
(1203, 1, 12, 'DESIGN.STRATEGY', '策略模式', NULL, 'LEAF', '{"corePoints":["消除 if-else 分支","与工厂模式配合","Spring 中的策略注入"]}', 3),
(1204, 1, 12, 'DESIGN.OBSERVER', '观察者模式', NULL, 'LEAF', '{"corePoints":["发布订阅解耦","Spring 事件机制","推模型与拉模型"]}', 4),
(1205, 1, 12, 'DESIGN.TEMPLATE', '模板方法模式', NULL, 'LEAF', '{"corePoints":["骨架固定、步骤延迟","钩子方法","JdbcTemplate 实例"]}', 5),
(1206, 1, 12, 'DESIGN.PROXY', '代理模式', NULL, 'LEAF', '{"corePoints":["静态与动态代理","JDK 与 CGLIB","AOP 中的应用"]}', 6),
(1207, 1, 12, 'DESIGN.CHAIN', '责任链模式', NULL, 'LEAF', '{"corePoints":["请求与处理者解耦","Servlet Filter 链","Netty pipeline"]}', 7),
(1208, 1, 12, 'DESIGN.SYSTEM_DESIGN', '系统设计方法论', NULL, 'LEAF', '{"corePoints":["估算与瓶颈定位","缓存/异步/分库分表","高可用：冗余与故障转移"]}', 8);


-- 面试与知识树绑定外键（V9；表定义在前、知识树在后，故约束放在文件末尾）
ALTER TABLE `interview_session`
    ADD CONSTRAINT `fk_interview_session_skill_tree` FOREIGN KEY (`skill_tree_id`)
        REFERENCES `skill_tree` (`id`) ON DELETE SET NULL;
ALTER TABLE `interview_plan_item`
    ADD CONSTRAINT `fk_interview_plan_item_knowledge_node` FOREIGN KEY (`knowledge_node_id`)
        REFERENCES `knowledge_node` (`id`) ON DELETE SET NULL;

-- ---------------------------------------------------------------------------
-- 报告知识证据与用户掌握度（V10）
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `report_knowledge_assessment` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `report_id` BIGINT UNSIGNED NOT NULL COMMENT '所属报告',
    `session_id` BIGINT UNSIGNED NOT NULL COMMENT '所属会话',
    `plan_item_id` BIGINT UNSIGNED NOT NULL COMMENT '所属计划项',
    `knowledge_node_id` BIGINT UNSIGNED NOT NULL COMMENT '知识节点',
    `outcome` VARCHAR(20) NOT NULL COMMENT 'STRONG_PASS / PASS / PARTIAL / FAIL / UNASSESSED',
    `difficulty` TINYINT UNSIGNED NULL COMMENT '题目难度',
    `followup_count` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '追问次数',
    `hint_used` TINYINT NOT NULL DEFAULT 0 COMMENT '是否使用提示',
    `rubric_hit_rate` DECIMAL(5,4) NULL COMMENT '评分点命中率',
    `gaps_json` JSON NULL COMMENT '遗漏评分点',
    `evidence_json` JSON NULL COMMENT '校验通过的证据',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (`id`),
    KEY `idx_ra_session` (`session_id`),
    KEY `idx_ra_node` (`knowledge_node_id`),
    CONSTRAINT `fk_ra_report` FOREIGN KEY (`report_id`)
        REFERENCES `report` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='单场单题知识证据';

CREATE TABLE IF NOT EXISTS `user_knowledge_mastery` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '归属用户',
    `knowledge_node_id` BIGINT UNSIGNED NOT NULL COMMENT '知识节点',
    `level` VARCHAR(20) NOT NULL COMMENT 'WEAK / NEEDS_PRACTICE / PRELIMINARY / MASTERED / UNKNOWN',
    `evidence_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '有效证据题数',
    `session_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '独立面试场数',
    `last_session_id` BIGINT UNSIGNED NULL COMMENT '最近一场会话',
    `last_assessed_at` DATETIME(3) NULL COMMENT '最近评估时间（UTC）',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mastery_user_node` (`user_id`, `knowledge_node_id`),
    CONSTRAINT `fk_mastery_user` FOREIGN KEY (`user_id`)
        REFERENCES `app_user` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_mastery_node` FOREIGN KEY (`knowledge_node_id`)
        REFERENCES `knowledge_node` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户知识掌握度';
