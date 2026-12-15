-- 测试专用 H2 表结构（仅用于自动化测试，与生产 MySQL 无关）。
CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(100),
    bio VARCHAR(500),
    avatar_file_key VARCHAR(255),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_app_user PRIMARY KEY (id),
    CONSTRAINT uk_app_user_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS stored_file (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    purpose VARCHAR(20) NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    content_type VARCHAR(100),
    size_bytes BIGINT UNSIGNED NOT NULL,
    sha256 CHAR(64),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_stored_file PRIMARY KEY (id),
    CONSTRAINT uk_stored_file_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_stored_file_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS resume (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    name VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL,
    source_type VARCHAR(20) NOT NULL,
    file_id BIGINT UNSIGNED NULL,
    raw_text MEDIUMTEXT NULL,
    -- H2 的 JSON 类型会在读回时把内容规范化成带引号的 JSON 字符串，
    -- 与 MySQL 的 JSON 列行为不一致，测试库改用 CLOB 存原始 JSON 文本。
    draft_json CLOB NULL,
    confirmed_json CLOB NULL,
    sections_json CLOB NULL,
    parent_id BIGINT UNSIGNED NULL,
    confirmed_at DATETIME(3) NULL,
    parse_error VARCHAR(1000) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_resume PRIMARY KEY (id),
    CONSTRAINT fk_resume_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS model_call (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NULL,
    session_id BIGINT UNSIGNED NULL,
    purpose VARCHAR(30) NOT NULL,
    provider VARCHAR(50) NOT NULL,
    model VARCHAR(100) NOT NULL,
    prompt_version VARCHAR(50) NULL,
    request_tokens INT UNSIGNED NOT NULL DEFAULT 0,
    response_tokens INT UNSIGNED NOT NULL DEFAULT 0,
    latency_ms INT UNSIGNED NULL,
    estimated_cost DECIMAL(12, 6) NULL,
    status VARCHAR(20) NOT NULL,
    error_message VARCHAR(2000) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_model_call PRIMARY KEY (id)
);

-- ---------------------------------------------------------------------------
-- 模拟面试归档表（H2 测试用；JSON 列用 CLOB，与现有 resume 字段一致）
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS interview_session (
    id BIGINT UNSIGNED NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    resume_id BIGINT UNSIGNED NULL,
    resume_snapshot_json CLOB NOT NULL,
    direction VARCHAR(50) NOT NULL,
    difficulty VARCHAR(20) NOT NULL,
    duration_minutes SMALLINT UNSIGNED NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'CREATED',
    phase VARCHAR(20) NULL,
    budget_json CLOB NOT NULL,
    started_at DATETIME(3) NULL,
    ended_at DATETIME(3) NULL,
    elapsed_seconds INT UNSIGNED NULL,
    main_asked SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    followup_used SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    hint_used SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    model_call_count INT UNSIGNED NOT NULL DEFAULT 0,
    token_used BIGINT UNSIGNED NOT NULL DEFAULT 0,
    end_reason VARCHAR(30) NULL,
    processing TINYINT NOT NULL DEFAULT 0,
    version INT UNSIGNED NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_interview_session PRIMARY KEY (id),
    CONSTRAINT fk_interview_session_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_session_resume FOREIGN KEY (resume_id) REFERENCES resume(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS interview_plan_item (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    seq SMALLINT UNSIGNED NOT NULL,
    phase VARCHAR(20) NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    source_ref VARCHAR(500) NULL,
    goal VARCHAR(1000) NOT NULL,
    rubric_json CLOB NOT NULL,
    expected_seconds INT UNSIGNED NOT NULL,
    max_followups TINYINT UNSIGNED NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    module VARCHAR(50) NULL,
    knowledge_point VARCHAR(200) NULL,
    difficulty TINYINT UNSIGNED NULL,
    allow_follow_up BOOLEAN NOT NULL DEFAULT TRUE,
    follow_up_pool_json CLOB NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_interview_plan_item PRIMARY KEY (id),
    CONSTRAINT uk_plan_item_session_seq UNIQUE (session_id, seq),
    CONSTRAINT fk_plan_item_session FOREIGN KEY (session_id)
        REFERENCES interview_session(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS interview_turn (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    plan_item_id BIGINT UNSIGNED NULL,
    seq INT UNSIGNED NOT NULL,
    role VARCHAR(20) NOT NULL,
    turn_type VARCHAR(20) NOT NULL,
    content CLOB NULL,
    client_message_id VARCHAR(64) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    followup_direction VARCHAR(200) NULL,
    CONSTRAINT pk_interview_turn PRIMARY KEY (id),
    CONSTRAINT uk_turn_session_seq UNIQUE (session_id, seq),
    CONSTRAINT uk_turn_session_client_msg UNIQUE (session_id, client_message_id),
    CONSTRAINT fk_turn_session FOREIGN KEY (session_id)
        REFERENCES interview_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_turn_plan_item FOREIGN KEY (plan_item_id)
        REFERENCES interview_plan_item(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS turn_evaluation (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id BIGINT UNSIGNED NOT NULL,
    turn_id BIGINT UNSIGNED NOT NULL,
    plan_item_id BIGINT UNSIGNED NULL,
    hit_points_json CLOB NULL,
    missed_points_json CLOB NULL,
    evidence_json CLOB NULL,
    signals_json CLOB NULL,
    suggested_action VARCHAR(20) NULL,
    followup_intent VARCHAR(500) NULL,
    schema_version VARCHAR(20) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    score TINYINT UNSIGNED NULL,
    action_taken VARCHAR(20) NULL,
    CONSTRAINT pk_turn_evaluation PRIMARY KEY (id),
    CONSTRAINT uk_turn_eval_turn UNIQUE (turn_id),
    CONSTRAINT fk_turn_eval_session FOREIGN KEY (session_id)
        REFERENCES interview_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_turn_eval_turn FOREIGN KEY (turn_id)
        REFERENCES interview_turn(id) ON DELETE CASCADE,
    CONSTRAINT fk_turn_eval_plan_item FOREIGN KEY (plan_item_id)
        REFERENCES interview_plan_item(id) ON DELETE SET NULL
);
