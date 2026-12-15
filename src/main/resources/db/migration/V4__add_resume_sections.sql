-- 保存从原文中识别出的章节结构，供预填、AI 解析与页面展示复用。
ALTER TABLE `resume`
    ADD COLUMN `sections_json` JSON NULL COMMENT '识别出的章节结构（JSON 数组）' AFTER `confirmed_json`;
