-- 简历解析失败时记录原因，便于前端提示用户（扫描件 / 文件损坏 / 格式不支持等）。
ALTER TABLE `resume`
    ADD COLUMN `parse_error` VARCHAR(1000) NULL COMMENT '解析失败原因；仅 PARSE_FAILED 状态有值' AFTER `confirmed_at`;
