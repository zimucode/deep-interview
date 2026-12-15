-- 仅创建数据库。建表交给应用启动时的 Flyway 自动迁移（V1 + V2）。
-- 用法：mysql -uroot -p < sql/01_create_database.sql
-- 也可以手动执行 sql/init.sql 一次完成建库建表，此时请设置 FLYWAY_ENABLED=false。

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `deepinterview`
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
