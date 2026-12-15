-- V5：模拟面试改为「活动态在 Redis，结束后归档 MySQL」后，归档所需字段补充。
-- 同时解除 model_call.session_id 的外键：模型调用在活动期间就实时写 MySQL，
-- 而 interview_session 行要到面试结束后才存在。删除归档面试时由应用层把 session_id 置 NULL。

ALTER TABLE interview_session
    ADD COLUMN elapsed_seconds INT UNSIGNED NULL COMMENT '实际用时（秒），结束时写入' AFTER ended_at,
    MODIFY COLUMN duration_minutes SMALLINT UNSIGNED NULL COMMENT '旧字段：不再按时间限制，保留兼容';

ALTER TABLE interview_plan_item
    ADD COLUMN module VARCHAR(50) NULL COMMENT '题目模块/分类',
    ADD COLUMN knowledge_point VARCHAR(200) NULL COMMENT '知识点',
    ADD COLUMN difficulty TINYINT UNSIGNED NULL COMMENT '该题难度 1~5',
    ADD COLUMN allow_follow_up TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许追问',
    ADD COLUMN follow_up_pool_json JSON NULL COMMENT '追问方向池';

ALTER TABLE interview_turn
    ADD COLUMN followup_direction VARCHAR(200) NULL COMMENT '追问选用的方向';

ALTER TABLE turn_evaluation
    ADD COLUMN score TINYINT UNSIGNED NULL COMMENT '模型评分 1~5',
    ADD COLUMN action_taken VARCHAR(20) NULL COMMENT 'Java 控制器最终动作',
    ADD UNIQUE KEY uk_turn_eval_turn (turn_id);

ALTER TABLE model_call DROP FOREIGN KEY fk_model_call_session;
