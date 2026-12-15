# DeepInterview

> 一个可自托管的 AI 模拟面试练习工具，面向程序员，首版聚焦 Java 后端与文字面试。

v0.1 功能模块：**用户中心、我的简历、模拟面试、报告分析**。

核心流程：邮箱注册/登录 → 在“我的简历”维护并确认简历 → 选择方向与难度、选一版简历 → 生成面试计划 → 文字模拟面试 → 查看分析报告。

追问只是面试过程中的一个环节，AI 会根据回答自然追问，并控制节奏，保证整场面试完整结束。

> 当前状态：**工程基础框架已初始化**，已实现邮箱注册登录、退出与个人资料查看/编辑；简历、模拟面试、报告分析等模块尚未实现。

## 技术栈

| 类别 | 选型 |
|---|---|
| 后端 | Java 17 LTS、Spring Boot 4.1.3、Spring AI 2.0.3、Spring Security（表单登录、Session、BCrypt） |
| 数据访问 | MyBatis Spring Boot Starter 4.1.0、Flyway、MySQL 8.4.13 LTS |
| 缓存与会话 | Redis（Spring Session Redis + Spring Cache / Spring Data Redis）、Lettuce |
| 构建 | Maven Wrapper 3.9.16 |
| 前端 | Vue 3.5.47、Vue Router 5.7.1、Pinia 4.1.0、Vite 8.4.3、TypeScript 6.0.3 |
| 前端工具 | Node.js 24 LTS、pnpm 11.18.0 |

## 目录结构

```text
DeepInterview/
├── pom.xml                     # 后端 Maven 配置
├── mvnw / mvnw.cmd             # Maven Wrapper
├── .mvn/                       # Wrapper 配置
├── docker-compose.yml          # MySQL 8.4 本地数据库
├── .env.example                # 环境变量示例
├── src/
│   ├── main/java/com/deepinterview/
│   │   ├── DeepInterviewApplication.java
│   │   ├── common/             # 公共 Web 支持
│   │   ├── config/             # 安全、CORS 等配置
│   │   ├── user/               # 用户中心模块
│   │   ├── resume/             # 我的简历模块
│   │   ├── interview/          # 模拟面试模块
│   │   └── report/             # 报告分析模块
│   ├── main/resources/
│   │   ├── application.yml
│   │   └── db/migration/       # Flyway 数据库脚本
│   └── test/                   # 后端测试
├── frontend/                   # Vue 3 + Vite 前端
└── docs/                       # 需求与开发文档
```

## 快速开始

环境要求：JDK 17+、Node.js 24+、pnpm 11.18.0、MySQL 8.0+（推荐 8.4 LTS）、Redis。

启动前确保本机 Redis 已运行（默认 `127.0.0.1:6379`，无密码）。未安装 Redis 时可从 [Redis for Windows](https://github.com/tporadowski/redis/releases) 选择较新的 5.x/7.x 版本；本项目仅验证过基础 Session 操作，详见开发环境说明。

### 1. 初始化 MySQL 数据库

```powershell
# 方式一：Docker Compose 启动 MySQL（自动创建 deepinterview 库）
docker compose up -d mysql

# 或使用本机 MySQL：只创建数据库，启动后端时由 Flyway 自动建表
mysql -uroot -p < sql/01_create_database.sql

# 或手动一次建库建表（Flyway 会把已有表自动基线化为版本 2）
mysql -uroot -p < sql/init.sql
```

默认数据库为 `deepinterview`，用户名和密码均为 `deepinterview`。可复制 `.env.example` 为 `.env` 后调整配置；`.env` 不要提交。

建库建表脚本位于 [sql/](sql/)，详细说明见 [sql/README.md](sql/README.md)。如果使用本机 MySQL，请在启动后端前配置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 环境变量。

### 2. 启动后端

```powershell
.\mvnw.cmd spring-boot:run
```

无需配置任何第三方登录凭据：启动后在登录页直接注册邮箱账号即可。

健康检查：`GET http://localhost:8080/api/v1/health`

### 3. 启动前端

```powershell
cd frontend
pnpm install
pnpm dev
```

打开 `http://localhost:3000`。

开发环境由 Vite 代理 `/api`、`/actuator` 到 `http://localhost:8080`，前后端保持同源。

### 当前已实现

- 邮箱 + 密码注册、登录与退出（Spring Security Session + BCrypt）、`GET /api/v1/me`、`PUT /api/v1/me/profile`
- 用户中心：头像上传 / 预览 / 替换 / 恢复默认、显示名与个人简介编辑
- 我的简历：上传 PDF / DOCX 或粘贴文本 → **版面感知提取（双栏不交错）** → 章节识别与自动预填 → 编辑核对 → 确认保存为可用版本；每个版本（含已可用版本）都可直接修改，也可复制新版本或删除；普通用户最多 10 份简历
- AI 结构化解析：在简历详情页点「AI 解析」→ 异步调用模型（默认 DeepSeek-Flash via MiniMax）→ 生成草稿供核对；失败时保留规则预填结果；`model_call` 记录 Token 用量与耗时
- 统一简历 JSON（`resume.v4`）：姓名、手机号、邮箱、出生日期、居住地、教育经历、工作/实习经历、项目经历、技能、证书；项目职责为 `{title, detail}` 对象数组，字段定义见 [docs/resume-schema.md](docs/resume-schema.md)
- Vue 前端：登录页、总览页、用户中心、我的简历列表与编辑页，以及模拟面试 / 报告分析占位页（这两个模块尚未实现）

### 运行测试

```powershell
# 后端：使用 H2 测试配置，不依赖本地 MySQL
.\mvnw.cmd test

# 前端
cd frontend
pnpm lint
pnpm build
```

## 环境配置

模型调用需要配置 API Key，完整说明见 [开发环境说明](docs/development.md)。

- 环境变量示例：根目录 `.env.example`、`frontend/.env.example`

## 文档

- [v0.1 需求分析](docs/requirements.md)
- [v0.1 系统设计](docs/system-design.md)
- [开发环境说明](docs/development.md)
- [当前开发进度](docs/progress.md)
- [简历统一输出结构 resume.v4](docs/resume-schema.md)
- [TODO 待办清单](docs/todo.md)
- [系统架构图汇总](docs/diagrams/index.html)（总体架构、状态机、核心时序与关键流程，图源文件见 `docs/diagrams/`）
