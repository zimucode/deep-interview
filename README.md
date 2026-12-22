<h1 align="center">DeepInterview</h1>

<p align="center">可自托管的开源 AI 模拟面试系统，面向程序员，首版聚焦 Java 后端文字面试。</p>

<p align="center">
  <a href="https://github.com/zimucode/deep-interview/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/zimucode/deep-interview/actions/workflows/ci.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue.svg"></a>
  <img alt="Java 17" src="https://img.shields.io/badge/Java-17-007396?logo=openjdk&logoColor=white">
  <img alt="Spring Boot 4.1" src="https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white">
  <img alt="Vue 3" src="https://img.shields.io/badge/Vue-3-4FC08D?logo=vuedotjs&logoColor=white">
</p>

---

## 简介

DeepInterview 让你用自己的简历，和 AI 进行一场会追问、有节奏的文字模拟面试，结束后拿到**每一题都有回答原文作证据**的分析报告，并把薄弱的知识点沉淀进一张属于自己的掌握度地图。

和“问一句答一句”的聊天机器人不同，它把面试当成一个完整流程来做：

- **面试有计划**：开始前先根据简历和难度生成题目计划，面试中由规则决定追问还是换题，不会跑题，也不会半途结束。
- **报告有证据**：每个评分点都能点开看到你当时的原话，模型不能凭空打分。
- **结果能积累**：面试中考察的知识点会记入知识树，多场累积后可以看出哪些已经掌握、哪些还薄弱。
- **模型自己带**：没有内置付费服务，每位用户在自己的账号里配置模型（API Key 加密存储）。

## 功能

### 简历管理

- 上传 PDF / DOCX 或直接粘贴文本，支持多版本，可复制、编辑、删除
- 版面感知提取：保留坐标与字号，双栏简历按栏读取，不会串行
- 自动识别章节并预填到表单，再由 AI 结构化为统一格式，用户核对确认后才可用于面试

### 模拟面试

- 三档难度，题量 8 / 10 / 12 题
- AI 面试官根据你的回答自然追问（每题最多 3 次），并控制整场节奏
- 回答流式输出，支持提示、跳过、提前结束，刷新页面后可恢复进度
- 可选绑定知识树，题目会落到具体知识点上

### 报告分析

- 技术能力分维度评分，职业素养给出行为观察
- 逐题分析：亮点、不足、逻辑问题与改进建议
- 所有评分都附带回答原文作为证据，并由服务端校验引用确实存在于你的回答中
- 报告在后台异步生成，失败可重试

### 知识掌握度

- 内置 Java 后端知识树：12 个模块、100 个知识点，每个知识点附核心要点
- 掌握度只来自面试中的真实表现，按规则累积：

  | 等级 | 判定规则 |
  |---|---|
  | 已掌握 | 两场及以上独立面试中表现良好 |
  | 初步掌握 | 只有一场正向证据 |
  | 待巩固 | 有部分掌握的证据 |
  | 薄弱 | 明确答错、或表示不会 |
  | 未考察 | 还没有证据（不等于不会） |

- 复习页按风险排序，每个知识点的详情可以跳回对应场次的报告

### 模型接入

- 每位用户自己配置模型，预置 DeepSeek、通义千问、OpenAI、Kimi、智谱 GLM、MiniMax、MiMo，也支持任意 OpenAI 兼容接口的自定义供应商
- API Key 使用 AES-GCM 加密后入库，可测试连通性、切换默认供应商
- 所有模型调用都记录用量、耗时和结果

### 其他

- 邮箱注册登录，会话存于 Redis
- 个人资料与头像
- 不配置模型也能用：Mock 模式下返回固定数据，可完整走通流程

## 界面预览

![首页总览](docs/images/home.png)

<table>
  <tr>
    <td width="50%"><img src="docs/images/interview.png" alt="模拟面试配置页"></td>
    <td width="50%"><img src="docs/images/report-list.png" alt="报告分析列表"></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/resumes.png" alt="我的简历"></td>
    <td width="50%"><img src="docs/images/model-access.png" alt="模型接入"></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/knowledge.png" alt="专业知识：知识地图与掌握度"></td>
    <td width="50%"><img src="docs/images/profile.png" alt="用户中心"></td>
  </tr>
</table>

## 设计要点

![系统技术架构图](docs/diagrams/architecture-overview.png)

- **面试状态机**：`已创建 → 计划就绪 → 进行中 → 已结束`，每一步都有明确的入口和出口；进行中的状态放在 Redis，结束后归档到 MySQL。
- **规则与模型分工**：模型只负责出题、评估和表达；“是否追问、是否换题、是否提前结束”由 Java 规则根据评估结果决定。
- **评估即证据**：评估阶段逐个评分点记录是否命中及对应原话，报告阶段直接复用这些事实。因此一场报告只需调用模型 2 次（逐题点评 1 次、整体汇总 1 次），而不是每题各调一次。
- **输出可靠性**：模型返回的 JSON 被截断时会自动修复并重新解析；证据引文、评分点命中都经过服务端校验，不可信的内容会被丢弃。

## 技术栈

| 层 | 选型 |
|---|---|
| 后端 | Java 17、Spring Boot 4.1、Spring AI 2.0、Spring Security |
| 数据访问 | MyBatis、Flyway |
| 数据库 | MySQL 8.x |
| 缓存与会话 | Redis（Spring Session、Spring Cache） |
| 文档解析 | PDFBox（PDF）、Apache POI（DOCX） |
| 前端 | Vue 3、TypeScript、Pinia、Vue Router、Vite |

前端没有引入组件库和图标库，界面由项目自行实现。

## 快速开始

### 环境要求

- JDK 17 及以上
- Node.js 24 及以上、pnpm
- MySQL 8.0 及以上
- Redis

### 1. 准备数据库

用 Docker Compose 启动 MySQL（会自动创建 `deepinterview` 库）：

```bash
docker compose up -d mysql
```

也可以使用已有的 MySQL，只需创建数据库：

```bash
mysql -uroot -p < sql/01_create_database.sql
```

表结构由 Flyway 在后端启动时自动创建和升级，不需要手动建表。使用本机 MySQL 时，请把 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 配置为环境变量（可参考 `.env.example`）。

### 2. 启动 Redis

需要本机或可达的 Redis 实例，默认地址 `127.0.0.1:6379`，无密码。

### 3. 启动后端

```bash
./mvnw spring-boot:run      # Windows: .\mvnw.cmd spring-boot:run
```

启动后访问健康检查：`http://localhost:8080/api/v1/health`

### 4. 启动前端

```bash
cd frontend
pnpm install
pnpm dev
```

打开 `http://localhost:3000`，注册账号即可使用。开发环境下前端会把 `/api` 请求代理到后端。

### 配置模型

登录后进入「用户中心」→「模型接入」，添加一个供应商并填入 API Key，点击测试连接后设为默认。

加密保存用户 API Key 需要给后端配置环境变量 `AI_CONFIG_MASTER_KEY`，值为 Base64 编码的 32 字节随机数：

```bash
openssl rand -base64 32
```

如果只想先看看效果，可以设置 `AI_MODE=mock` 启动后端。此时不需要任何 API Key，模型相关环节返回固定数据，完整流程可以走通。

更多环境变量说明见 [.env.example](.env.example) 和 [开发环境说明](docs/development.md)。

## 运行测试

```bash
# 后端（使用内存数据库，不依赖本地 MySQL）
./mvnw test

# 前端
cd frontend
pnpm lint
pnpm typecheck
pnpm build
```

## 目录结构

```text
DeepInterview/
├── pom.xml                     # 后端依赖与构建
├── docker-compose.yml          # 本地 MySQL
├── .env.example                # 环境变量示例
├── sql/                        # 建库脚本
├── src/
│   ├── main/java/com/deepinterview/
│   │   ├── ai/                 # 模型适配、用户模型路由、调用记录
│   │   ├── document/           # PDF / DOCX 文本提取
│   │   ├── resume/             # 简历管理
│   │   ├── interview/          # 模拟面试（状态机、计划、评估）
│   │   ├── report/             # 报告生成
│   │   ├── skilltree/          # 知识树
│   │   ├── review/             # 知识掌握度
│   │   ├── user/               # 用户中心
│   │   ├── storage/            # 文件存储
│   │   ├── common/             # 通用 Web 支持
│   │   └── config/             # 安全等配置
│   ├── main/resources/
│   │   ├── application.yml
│   │   └── db/migration/       # Flyway 迁移脚本
│   └── test/                   # 后端测试
├── frontend/                   # Vue 3 前端
├── docs/                       # 需求、设计与开发文档
└── README.md
```

## 文档

- [需求分析](docs/requirements.md)
- [系统设计](docs/system-design.md)
- [开发环境说明](docs/development.md)
- [简历统一数据结构](docs/resume-schema.md)
- [Java 后端知识树](docs/java-backend-skill-tree.md)
- [开发进度](docs/progress.md) 与 [待办清单](docs/todo.md)

## 路线图

- [ ] 按掌握度加权抽取面试题，优先考察薄弱知识点
- [ ] 用 AI 根据岗位描述生成自定义知识树
- [ ] 报告导出 PDF
- [ ] 持续集成与 Docker 部署
- [ ] 登录失败限流、找回密码

完整清单见 [docs/todo.md](docs/todo.md)。

## 参与贡献

欢迎提交 Issue 和 Pull Request。提交前请确保后端测试、前端 lint 与类型检查通过。

## 许可证

本项目基于 [Apache License 2.0](LICENSE) 开源。
