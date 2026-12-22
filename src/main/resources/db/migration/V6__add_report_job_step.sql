-- V6：报告分析初版（语言描述型报告）。
--
-- V2 已经建好 report（每场面试一份报告）与 report_job（每场面试一条任务）；
-- 本次补充 report_job_step：把「逐题分析」与「整体汇总」拆成可独立重试的步骤，
-- 单题失败不影响其他题的结果，汇总失败也不覆盖已通过的单题结果。
--
-- 说明：
-- 1. report / report_job 的结构沿用 V2，不做修改；
-- 2. step_key 形如 question:3 / summary，作用域限定在单场面试；
-- 3. result_json 只存已通过服务端校验的单元结果，模型原始输出不入库；
-- 4. 删除面试记录时按外键级联清理本表。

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
