-- 给已存在的 deepinterview 账号授予 deepinterview 库的权限。
-- 需要以 root 或有管理权限的账号执行（例如：mysql -uroot -p < sql/02_grant_app_user.sql）。
-- 前提：'deepinterview'@'localhost' 账号已存在（当前 IDEA 中配置的 DB_USERNAME 就是 deepinterview）。
--
-- 如果 deepinterview 账号还不存在，请先创建（把 <APP_PASSWORD> 替换成你自己的密码）：
--   CREATE USER 'deepinterview'@'localhost' IDENTIFIED BY '<APP_PASSWORD>';
-- 如果是使用 127.0.0.1 主机名连接，可能还需要创建 'deepinterview'@'127.0.0.1' 或 'deepinterview'@'%'。

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `deepinterview`
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

GRANT ALL PRIVILEGES ON `deepinterview`.* TO 'deepinterview'@'localhost';
FLUSH PRIVILEGES;

-- 验证当前账号权限（应能看到 GRANT ALL PRIVILEGES ON `deepinterview`.*）：
-- SHOW GRANTS FOR 'deepinterview'@'localhost';
