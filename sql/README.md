# SQL 初始化说明

本目录是 DeepInterview 的 MySQL 建库建表脚本（MySQL 8.0+，推荐 MySQL 8.4 LTS）。

| 文件 | 说明 |
|---|---|
| `01_create_database.sql` | 仅创建 `deepinterview` 数据库，表和 Flyway 历史交给应用启动时自动迁移（V1 + V2） |
| `02_grant_app_user.sql` | 以 root/管理员执行：创建数据库并给已存在的 `deepinterview@localhost` 账号授予库权限 |
| `init.sql` | 完整脚本：创建数据库 + 所有表，适合手动执行或查看整体表结构 |
| `../src/main/resources/db/migration/V1__create_app_user.sql` | Flyway V1：`app_user` 表 |
| `../src/main/resources/db/migration/V2__create_core_tables.sql` | Flyway V2：其余 9 张业务表，与 `init.sql` 中的定义一致 |
| `../src/main/resources/db/migration/V3__add_resume_parse_error.sql` | Flyway V3：给 `resume` 表增加 `parse_error` 列 |

## 两种初始化方式（二选一）

### 方式 A：应用启动时自动建表（推荐）

```powershell
# 1. 只创建数据库
mysql -uroot -p < sql/01_create_database.sql

# 2. 配置好 DB_URL / DB_USERNAME / DB_PASSWORD 后启动后端
.\mvnw.cmd spring-boot:run
```

应用启动时 Flyway 会自动执行 `V1`、`V2` 两个迁移脚本，创建全部表。

### 方式 B：手动执行完整脚本

```powershell
mysql -uroot -p < sql/init.sql
```

启动后端时，Flyway 会检测到已有表但没有历史表，自动把现有结构登记为基线版本 `2`（对应 V1、V2 的完整结构），后续迁移从 V3 开始，不需要额外配置。

如果不想让应用管理迁移，也可以关闭 Flyway：

```powershell
$env:FLYWAY_ENABLED = "false"
```

（或在 IDEA Run Configuration 添加环境变量 `FLYWAY_ENABLED=false`。）

## 表清单

| 表 | 模块 | 说明 |
|---|---|---|
| `app_user` | 用户中心 | 邮箱密码账号、显示名、简介、头像文件键 |
| `stored_file` | 文件元数据 | 头像、简历等上传文件元数据 |
| `resume` | 我的简历 | 简历版本、解析草稿、确认内容 |
| `interview_session` | 模拟面试 | 面试会话、配置、预算、状态、计数 |
| `interview_plan_item` | 模拟面试 | 面试计划项与评分要点 |
| `interview_turn` | 模拟面试 | 对话轮次 |
| `turn_evaluation` | 报告分析 | 逐轮评估与证据 |
| `report` | 报告分析 | 面试报告 |
| `report_job` | 报告分析 | 报告生成任务 |
| `model_call` | AI 调用 | 模型调用用量记录 |

## 注意

- 所有表使用 InnoDB、`utf8mb4`、`utf8mb4_0900_ai_ci`（需要 MySQL 8.0+）；时间字段为 UTC 的 `DATETIME(3)`；
- `init.sql` 对应 Flyway 的 V1 + V2 状态；`resume.parse_error` 列由 V3 迁移补充，手动建表后启动应用也会自动补上；
- 删除面试会话会级联删除计划项、轮次、评估、报告、报告任务；`model_call` 的关联字段置空以保留调用记录；
- 删除简历版本时，历史面试记录保留（`interview_session.resume_id` 置空，快照字段仍保存当时内容）；
- 请通过环境变量配置数据库密码，不要把真实密码提交到仓库。

## 启动报错排查

如果启动时报 `Cannot resolve reference to bean 'sqlSessionTemplate'` 或 `appUserMapper` 创建失败，请查看完整异常最下面的 `Caused by`。常见原因是数据库账号没有建库/建表权限，或 `deepinterview` 数据库尚未创建。

以 root 或有管理权限的账号执行一次：

```powershell
mysql -uroot -p < sql/02_grant_app_user.sql
```

如果账号 `deepinterview@localhost` 还不存在，请先创建（把密码换成自己的）：

```sql
CREATE USER 'deepinterview'@'localhost' IDENTIFIED BY '你的密码';
```

然后确认 IDEA 运行配置里的 `DB_USERNAME`、`DB_PASSWORD` 与 MySQL 中的账号一致，并重新启动后端。应用启动时 Flyway 会自动执行 V1/V2 建表。
