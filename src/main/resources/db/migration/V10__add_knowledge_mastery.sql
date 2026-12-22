-- 报告知识证据与用户掌握度（执行计划 3.5）
-- report_knowledge_assessment：单场单题的知识证据，报告成功后生成，随报告级联删除。
-- user_knowledge_mastery：用户×节点掌握度，由证据重算，单场最多「初步掌握」，≥2 场独立正向证据才「已掌握」。

CREATE TABLE IF NOT EXISTS report_knowledge_assessment (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  report_id BIGINT UNSIGNED NOT NULL,
  session_id BIGINT UNSIGNED NOT NULL,
  plan_item_id BIGINT UNSIGNED NOT NULL,
  knowledge_node_id BIGINT UNSIGNED NOT NULL,
  outcome VARCHAR(20) NOT NULL COMMENT 'STRONG_PASS / PASS / PARTIAL / FAIL / UNASSESSED',
  difficulty TINYINT UNSIGNED NULL,
  followup_count TINYINT UNSIGNED NOT NULL DEFAULT 0,
  hint_used TINYINT NOT NULL DEFAULT 0,
  rubric_hit_rate DECIMAL(5,4) NULL,
  gaps_json JSON NULL,
  evidence_json JSON NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_ra_session (session_id),
  KEY idx_ra_node (knowledge_node_id),
  CONSTRAINT fk_ra_report FOREIGN KEY (report_id) REFERENCES report(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS user_knowledge_mastery (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  knowledge_node_id BIGINT UNSIGNED NOT NULL,
  level VARCHAR(20) NOT NULL COMMENT 'WEAK / NEEDS_PRACTICE / PRELIMINARY / MASTERED / UNKNOWN',
  evidence_count INT UNSIGNED NOT NULL DEFAULT 0,
  session_count INT UNSIGNED NOT NULL DEFAULT 0,
  last_session_id BIGINT UNSIGNED NULL,
  last_assessed_at DATETIME(3) NULL,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mastery_user_node (user_id, knowledge_node_id),
  CONSTRAINT fk_mastery_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
  CONSTRAINT fk_mastery_node FOREIGN KEY (knowledge_node_id) REFERENCES knowledge_node(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;