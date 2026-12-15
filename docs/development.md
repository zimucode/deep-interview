# 开发环境说明

## 1. 环境基线

以下版本为当前骨架已配置并验证的基线：

| 工具 | 版本 |
|---|---|
| JDK | 17.0.10（LTS） |
| Maven | 通过 Maven Wrapper 使用 3.9.16 |
| Node.js | 24.18.1（LTS） |
| pnpm | 11.18.0 |
| MySQL | 8.4.13 LTS（Docker Compose 配置） |
| Redis | 3.2.100（本机已安装，仅验证基础 Session 读写；生产建议使用较新版本） |
| 前端 | Vue 3.5.47、Vue Router 5.7.1、Pinia 4.1.0、Vite 8.4.3、TypeScript 6.0.3 |

说明：Spring Boot 4.1.3 官方基线为 Java 17，Spring AI 2.0.3 字节码目标也是 Java 17，因此骨架使用本机已有的 JDK 17。后续如需使用 JDK 21，可将 `pom.xml` 中的 `java.version` 改为 21 并切换 IDE SDK，不影响其他配置。

## 2. IntelliJ IDEA 中打开

项目已经把 `pom.xml` 放在仓库根目录，**不需要再“新建项目”**。

1. 在 IntelliJ 中选择 **File → Open**，打开 `D:\Code\DeepInterview`。
2. 等待右下角 Maven 导入完成。如果没有自动识别，在 Project 面板右键 `pom.xml`，选择 **Add as Maven Project**；或打开 Maven 工具窗口，点击刷新。
3. Project SDK 选择 JDK 17。
4. 运行 `com.deepinterview.DeepInterviewApplication`。

## 3. 启动本地数据库

需要已安装 Docker Desktop，且当前目录为仓库根目录：

```powershell
docker compose up -d mysql
docker compose ps
```

默认连接信息：

| 配置 | 默认值 |
|---|---|
| Host | `localhost` |
| Port | `3306` |
| Database | `deepinterview` |
| Username | `deepinterview` |
| Password | `deepinterview` |

`docker compose` 会读取根目录 `.env`（可从 `.env.example` 复制）。Spring Boot 不会自动读取 `.env`，在 IDEA 中运行时请把环境变量配置到 Run Configuration，或直接使用 `application.yml` 中与 Compose 对齐的默认值。

使用本机 MySQL 时，项目 `sql/` 目录提供了建库建表脚本：

- `sql/01_create_database.sql`：只创建 `deepinterview` 数据库，启动后端时由 Flyway 执行 `V1`、`V2` 自动建表（推荐）；
- `sql/init.sql`：手动一次完成建库建表，适合用 Navicat 等工具执行；启动时 Flyway 会自动把已有结构登记为基线版本 2，后续迁移从 V3 开始。

详细说明见 [sql/README.md](../sql/README.md)。

## 4. 启动后端

#### 启动 Redis（Session 与缓存依赖）

登录 Session 现在存储在 Redis 中，启动后端前需要确保 Redis 正在运行：

```powershell
# 本机安装目录（示例）
cd D:\Dev\Redis-windows-x64-3.2.100
.\redis-server.exe .\redis.windows.conf

# 验证
.\redis-cli.exe ping   # 应返回 PONG
```

默认配置连接 `127.0.0.1:6379`，无密码，使用 DB 0；Session 键前缀为 `deepinterview:session:`，缓存前缀为 `deepinterview:cache:`。生产环境请在 `application.yml` 对应环境变量中配置 Redis 地址和密码。

说明：Redis for Windows 3.2.100 版本较老，本项目已实测邮箱注册、登录、`/me`、退出与 Session 写入/删除均正常；部署到 Linux 时建议使用 Redis 7.x 或 8.x 并开启密码/内网访问控制。

#### 启动 Spring Boot

```powershell
.\mvnw.cmd spring-boot:run
```

验证：

```powershell
Invoke-RestMethod http://localhost:8080/api/v1/health
```

预期返回：

```json
{"status":"UP","service":"deepinterview"}
```

## 5. 启动前端

```powershell
cd frontend
pnpm install
pnpm dev
```

访问 `http://localhost:3000`。Vite 开发服务器会把 `/api`、`/actuator` 代理到 `http://localhost:8080`，前后端同源，登录 Cookie 与 CSRF 令牌无需额外配置。前端 API 前缀通过 `VITE_API_BASE_URL` 配置，示例见 `frontend/.env.example`。

登录使用邮箱 + 密码（Spring Security 表单登录），注册和登录接口为 `/api/v1/auth/register`、`/api/v1/auth/login`，退出为 `/api/v1/auth/logout`。首次使用请在登录页切换到“注册”创建账号。

## 6. 环境变量

可参考根目录 `.env.example`：

| 变量 | 说明 |
|---|---|
| `DB_URL` | MySQL JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | 应用数据库账号 |
| `FLYWAY_ENABLED` | 是否在启动时自动执行 Flyway 迁移，默认 `true`；手动执行 `sql/init.sql` 后设为 `false` |
| `AI_API_KEY` | 模型供应商 API Key |
| `AI_BASE_URL` | OpenAI 兼容接口地址；使用兼容供应商时修改为对应地址（当前：`https://api.minimax.cn/v1`） |
| `AI_CHAT_MODEL` | 聊天模型名（当前：`DeepSeek-Flash`） |
| `AI_MODE` | `real`（默认，调用真实模型）或 `mock`（返回固定数据，用于无密钥演示/测试） |
| `AI_MAX_RESUME_CHARS` | 送入模型的简历内容最大字符数，默认 20000，超出截断 |
| `SERVER_PORT` | 后端端口，默认 8080 |
| `FRONTEND_URL` | 前端地址，用于 CORS 允许来源，默认 `http://localhost:3000` |
| `RESUME_MAX_PER_USER` | 普通用户可保存的简历数量上限，默认 10；文本创建、文件上传、复制新版本统一校验 |

登录不再依赖第三方 OAuth，部署时不需要配置 GitHub 回调地址。

## 7. 当前测试方式

- 后端：`.\mvnw.cmd test` 使用 `test` Profile 和测试专用的 H2 内存数据库（仅自动化测试使用，运行环境统一为 MySQL），Flyway 在测试配置中关闭。
- 前端：`pnpm lint`、`pnpm build`。
- 数据库迁移脚本位于 `src/main/resources/db/migration/`，启动真实 MySQL 时由 Flyway 执行。

## 8. 当前骨架范围

已完成：

- Maven 后端工程与 Spring Boot、Spring AI、MyBatis、MySQL/Flyway、Security（表单登录）、Actuator 依赖配置；
- 后端模块包层级：用户中心、我的简历、模拟面试、报告分析；
- 健康检查接口、基础安全与 CORS 配置、初始用户表迁移脚本；
- Vue 3 + Vite + TypeScript + Vue Router + Pinia 前端：登录页、总览页与各模块占位页；
- Maven Wrapper、pnpm 锁文件、Docker Compose MySQL 配置。
- 邮箱 + 密码注册登录（Spring Security 表单登录、Session、BCrypt 密码哈希）、退出登录、`GET /api/v1/me`、`PUT /api/v1/me/profile`、未登录 API 返回 401 JSON、CSRF Cookie 下发。

尚未实现：

- 用户头像上传与恢复默认头像；
- 我的简历、模拟面试、报告分析三个模块的具体业务逻辑与接口。
- 简历上传解析、面试流程、报告生成等具体功能。
