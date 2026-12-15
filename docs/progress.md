# DeepInterview 开发进度

> 更新时间：2026-12-15  
> 当前阶段：v0.1 开发中——用户中心、我的简历已完成；模拟面试前后端初版已实现，等待真实环境/浏览器手动验证与报告分析。
> 待办事项统一维护在 [todo.md](todo.md)。

## 1. 总体进度

| 阶段 / 模块 | 状态 | 说明 |
|---|---|---|
| 需求分析 | ✅ 已完成 | [requirements.md](requirements.md)，v0.1 四个模块：用户中心、我的简历、模拟面试、报告分析 |
| 系统设计 | ✅ 初稿完成 | [system-design.md](system-design.md)：架构、领域模型、数据库、接口、AI 编排、安全、可靠性 |
| 工程骨架 | ✅ 已完成 | Maven + Spring Boot + MyBatis 后端、Vue 3 + Vite 前端、Docker Compose（MySQL）、Flyway 迁移 |
| 用户中心：邮箱注册登录 | ✅ 已完成 | 注册、登录、退出、Session、BCrypt、CSRF、401 JSON |
| 用户中心：个人资料 | ✅ 基础完成 | 显示名、个人简介查看与编辑；登录邮箱只读 |
| 用户中心：头像上传 | ✅ 已完成 | PNG/JPG/WebP 上传、预览确认、替换、读取、恢复默认；本地存储 + `stored_file` 元数据 |
| Redis 会话与缓存 | ✅ 已完成 | Spring Session Redis 存储登录 Session；Spring Cache 使用 Redis |
| 我的简历 | ✅ 主要完成 | 上传（PDF/DOCX/粘贴文本）、**布局感知提取**、章节识别与预填、**AI 结构化解析**、草稿编辑、确认、**各版本直接修改（含可用版本）**、复制新版本、删除；普通用户最多 10 份 |
| 模拟面试 | 🟡 前后端初版 | 选项/异步计划/简历快照/状态机/SSE 回答/评估决策/追问上限/素养提前结束/Redis 活动态 + MySQL 归档已实现；前端配置页 + 面试室 + SSE 消费已实现；未在真实 MySQL+Redis+真实模型上验证 |
| 报告分析 | ⬜ 未开始 | 目前仅有前端占位页面 |
| AI 模型接入 | ✅ 已接入简历解析、面试计划/评估/面试官 | `AiClient` 增加 `stream`；`MockAiClient` 按 purpose 返回模拟面试 JSON/文本；DeepSeek-Flash（MiniMax）简历解析真实调用已跑通；`model_call` 记录用量 |
| 复习提醒 | ⬜ 未开始 | 已移出 v0.1 范围，列入后续版本 |
| Git / CI / 部署 | ⬜ 未开始 | 尚未 `git init`，无 GitHub Actions、Docker 镜像、线上部署 |

## 2. 当前可运行的功能

### 2.1 后端接口

| 方法 | 路径 | 状态 | 说明 |
|---|---|---|---|
| GET | `/api/v1/health` | ✅ | 健康检查，公开 |
| POST | `/api/v1/auth/register` | ✅ | JSON 邮箱注册：`email`、`password`、可选 `displayName` |
| POST | `/api/v1/auth/login` | ✅ | 表单登录：`email`、`password`，成功后建立 Redis Session |
| POST | `/api/v1/auth/logout` | ✅ | 退出登录，删除 Redis 中的 Session |
| GET | `/api/v1/me` | ✅ | 当前登录用户信息 |
| PUT | `/api/v1/me/profile` | ✅ | 修改显示名和个人简介 |
| POST | `/api/v1/me/avatar` | ✅ | 上传/替换头像（multipart `file`，PNG/JPG/WebP，≤2MB） |
| GET | `/api/v1/me/avatar?v=...` | ✅ | 读取当前自定义头像（需登录） |
| DELETE | `/api/v1/me/avatar` | ✅ | 删除自定义头像，恢复默认文字头像 |
| GET | `/api/v1/files/{id}` | ✅ | 读取本人文件（简历原件等），带归属校验与 `nosniff` |
| GET | `/api/v1/resumes` | ✅ | 简历版本列表 |
| GET | `/api/v1/resumes/quota` | ✅ | 当前用户的简历数量配额：`used` / `limit`（默认上限 10） |
| POST | `/api/v1/resumes` | ✅ | 上传简历文件（multipart `file`，PDF/DOCX，≤5MB） |
| POST | `/api/v1/resumes/text` | ✅ | 用粘贴文本创建简历版本 |
| GET | `/api/v1/resumes/{id}` | ✅ | 简历版本详情（原文 + 草稿 + 已确认内容） |
| PUT | `/api/v1/resumes/{id}/draft` | ✅ | 保存修改（名称 + 结构化内容）；`READY` 版本可直接修改，保存后同步 `draft/confirmed` 并保持可用 |
| POST | `/api/v1/resumes/{id}/confirm` | ✅ | 把 `DRAFT` / `PARSE_FAILED` 确认保存为可用版本 |
| POST | `/api/v1/resumes/{id}/versions` | ✅ | 复制已有版本为新版本（受数量上限约束） |
| POST | `/api/v1/resumes/{id}/prefill` | ✅ | 对指定章节重新生成预填内容 |
| POST | `/api/v1/resumes/{id}/parse` | ✅ | 触发 AI 解析（异步，202），前端轮询详情；`READY` 也可重新解析，解析完成后回到 `DRAFT` 待重新确认；`PARSING` 返回 409 |
| DELETE | `/api/v1/resumes/{id}` | ✅ | 删除简历版本，清理原始文件 |
| GET | `/api/v1/interviews` | ✅ | 当前用户的面试记录（进行中来自 Redis，已归档来自 MySQL） |
| GET | `/api/v1/interviews/options` | ✅ | 方向与三档难度（题量 8/10/12 + 题型配比），不含时长 |
| POST | `/api/v1/interviews` | ✅ | 选 READY 简历 + 难度创建会话（201 `CREATED`），异步生成计划 |
| GET | `/api/v1/interviews/{id}` | ✅ | 会话详情：状态、进度、计划概览、轮次、用时；先读 Redis 再读 MySQL |
| POST | `/api/v1/interviews/{id}/plan` | ✅ | 计划失败重试（202） |
| POST | `/api/v1/interviews/{id}/start` | ✅ | 开始面试：生成首题，写 `started_at`，进入 `IN_PROGRESS` |
| POST | `/api/v1/interviews/{id}/turns` | ✅ | 提交回答：SSE `message`/`state`/`done`/`error`；评估 → Java 决策 → 流式发言 |
| POST | `/api/v1/interviews/{id}/hint` | ✅ | 每题最多一次提示，重复返回 409 |
| POST | `/api/v1/interviews/{id}/skip` | ✅ | 跳过当前主问题并推进到下一题 |
| POST | `/api/v1/interviews/{id}/finish` | ✅ | 用户主动结束并归档 MySQL |
| DELETE | `/api/v1/interviews/{id}` | ✅ | 删除进行中的 Redis 活动态或已归档记录 |

### 2.2 已实现的业务规则

- 邮箱统一转小写并校验格式；密码长度 8–64 位；
- 重复邮箱注册返回 `409` 和“该邮箱已注册”；
- 密码使用 BCrypt 哈希保存，数据库不存明文；
- 登录失败统一返回 `401`“邮箱或密码错误”；
- 未登录访问 `/api/v1/me` 等接口返回 `401` JSON；
- 受保护接口通过 Spring Security Session 鉴权；
- CSRF 防护开启，前端从 `XSRF-TOKEN` Cookie 读取令牌并通过 `X-XSRF-TOKEN` 请求头回传；
- 登录成功后重新请求 `/api/v1/me`，同时获取轮换后的 CSRF Cookie；
- 退出后旧 Session 失效；
- 用户之间数据隔离（当前仅用户自身资料；后续业务接口继续遵循）。
- 每版简历都可以直接修改：`READY` 版本不再冻结，保存时会同时更新草稿与已确认内容并保持可用；修改不会新建副本。修改名称时未传 `content` 不会清空已有内容。
- 普通用户最多保存 **10 份简历**（含全部状态与派生版本），可通过 `RESUME_MAX_PER_USER` 调整；文本创建、文件上传、复制新版本三条路径统一校验，超限返回 409，删除后可继续创建。创建时先锁用户行再计数，避免并发突破上限。
- 对 `READY` 版本执行 AI 重新解析会覆盖草稿并把版本置为 `DRAFT`，需要用户重新确认后才恢复可用。
- 模拟面试**按大纲推进、不按时间结束**：校招初级 8 题、社招中级 10 题、社招高级 12 题；没有时长选择、倒计时或 `TIME_UP` 结束。
- 面试每道主问题最多追问 3 次、换题后重置；是否追问看评估模型的 `suggestedAction` 与方向池，Java 只执行硬性上限/方向合法性；`NEXT` 立即换题。
- 评估为 JSON（score、suggestedAction、signals、evidence、conduct），由与否以模型建议为准；代码不按固定分数线复算。`conduct.severity=SEVERE` 且有候选人原话才会 `CONDUCT_END` 提前结束。
- 面试活动态（计划/轮次/评估/进度）只存 Redis，结束后一次事务归档 MySQL 四张表；`started_at`/`ended_at`/`elapsed_seconds` 记录用时，只展示不计时判断。
- 面试创建时深拷贝 `READY` 简历的 `confirmed` 内容作为快照，之后修改/删除简历不影响已创建/已归档面试。
- 面试创建、会话 id、计划/归档写入 `model_call` 记录；V5 迁移新增归档字段并移除 `model_call.session_id` 外键（活动期间即可实时写调用记录）。

### 2.3 前端页面

| 页面 | 状态 | 说明 |
|---|---|---|
| 登录 / 注册页 `/login` | ✅ | 邮箱 + 密码表单，支持登录与注册切换、错误提示 |
| 总览页 `/` | ✅ 基础 | 已登录首页，四个模块入口卡片 |
| 用户中心 `/profile` | ✅ 已完成 | 头像预览/上传/替换/恢复默认、显示名与简介编辑、账号信息 |
| 我的简历 `/resumes` | ✅ 已完成 | 列表 + 上传（文件/粘贴文本）+ 状态标签 + 用量（已用/上限）+ 删除 + 复制新版本；到达上限时禁用上传/复制并提示 |
| 简历详情 `/resumes/:id` | ✅ 已完成 | 左原文右结构化表单，章节面板，**AI 解析按钮 + 解析中状态轮询**，所有版本均可编辑；可用版本显示「保存修改」，草稿版本显示「保存草稿 / 确认保存」 |
| 模拟面试 `/interviews` | ✅ 初版 | 方向/难度/READY 简历选择、题量与配比预览、面试记录列表（进行中/已结束）；创建接口后进入详情页 |
| 模拟面试 `/interviews/:id` | ✅ 初版 | 计划生成中轮询、计划预览与开始、文字面试室（SSE 流式、已用时、提示/跳过/结束、重试）、结束后报告生成占位加载动画 |
| 报告分析 `/reports` | 🟡 占位页 | 展示引导文案，接口未实现 |

- 路由守卫：未登录访问受保护页面跳转 `/login`，登录后回到原来要访问的页面；
- 页面顶部导航：总览 / 我的简历 / 模拟面试 / 报告分析 / 个人资料 + 当前用户 + 退出登录；
- 无自定义头像时显示显示名/邮箱首字符的圆形占位；顶部头像与用户中心同步更新。
- 头像存储目录由 `APP_STORAGE_DIR` 配置，默认 `uploads/`；文件元数据记录在 `stored_file`，`app_user.avatar_file_key` 指向当前头像键。

### 2.4 数据与 Redis

- `app_user` 表：`id`、`email`（唯一）、`password_hash`、`display_name`、`bio`、`avatar_file_key`、时间字段；
- Flyway 脚本：`V1__create_app_user.sql`、`V2__create_core_tables.sql`、`V3__add_resume_parse_error.sql`、`V4__add_resume_sections.sql`、`V5__extend_interview_archive.sql`；
- MySQL 建库建表脚本位于 `sql/init.sql`；Flyway 迁移脚本为 `V1__create_app_user.sql`、`V2__create_core_tables.sql`；运行环境统一使用 MySQL（自动化测试仍使用 H2 内存库，仅限测试）；
- 登录 Session 存 Redis：默认 `127.0.0.1:6379`，键前缀 `deepinterview:session:`，Session 超时 12 小时；
- 通用缓存使用 Redis：前缀 `deepinterview:cache:`，默认 TTL 30 分钟（目前尚无具体 `@Cacheable` 业务缓存）。
- 面试活动态 Redis 键：`deepinterview:interview:session:{id}`（JSON，TTL 24h）、`deepinterview:interview:user:{userId}:active`（Set）、`deepinterview:interview:session-seq`（会话 id 分配）；结束后归档并从 Redis 删除。

## 3. 技术栈与版本基线

| 类别 | 当前版本 / 选型 |
|---|---|
| JDK | Java 17.0.10（LTS） |
| 构建 | Maven Wrapper 3.9.16 |
| 后端 | Spring Boot 4.1.3 |
| AI | Spring AI 2.0.3（已接入简历解析；面试计划/评估/面试官支持 Mock 与流式适配） |
| 安全 | Spring Security（表单登录、Session、BCrypt、CSRF） |
| 持久层 | MyBatis Spring Boot Starter 4.1.0，不使用 JPA / MyBatis-Plus |
| 数据库 | MySQL 8.4.13 LTS（Docker Compose 配置，未在真实 MySQL 上验证） |
| 缓存 / 会话 | Redis 3.2.100（本机 `D:\Dev\Redis-windows-x64-3.2.100`）+ Spring Session Redis |
| 前端 | Vue 3.5.47、Vue Router 5.7.1、Pinia 4.1.0、Vite 8.4.3、TypeScript 6.0.3 |
| 前端工具 | Node.js 24.18.1、pnpm 11.18.0 |

## 4. 验证情况

### 4.1 已通过

- 后端 `.\mvnw.cmd test`：**上次验证 63 个测试，0 失败**（其中 1 个真实模型联通性测试在未设置 `AI_API_KEY` 环境变量时跳过）；本轮新增删除权限/CSRF 用例 `deleteRequiresOwnerAndCsrf`，待下次全量运行确认，覆盖：
  - Spring 上下文启动、Redis CacheManager 生效；
  - 健康检查公开访问；
  - 邮箱注册成功、重复邮箱 409、邮箱/密码校验 400；
  - 登录成功 204、密码错误 401、缺少 CSRF 403；
  - 登录后 `/api/v1/me` 200、退出后 401；
  - 密码哈希与显示名/简介规范化。
  - 头像上传、读取、替换、删除；伪造图片与 SVG 被拒绝；超过 2MB 返回 413；不能读取他人头像；未登录上传 401。
  - 简历上传（PDF/DOCX/粘贴文本）、扩展名与文件头伪造拒绝、扫描件判定为 `PARSE_FAILED`；
  - 草稿编辑、确认保存、`READY` 版本可直接修改（`draft` 与 `confirmed` 同步更新、状态保持 `READY`）、仅改名称不清空内容、复制新版本、删除后文件一并清理；
  - 简历数量上限：文本创建/文件上传/复制新版本在达到上限时均返回 409，删除后可继续创建，配额按用户隔离；编辑已有版本不占用新名额；默认上限为 10；
  - 简历与文件的跨用户越权访问一律 404；`stored_file` 元数据与磁盘文件同步删除。
  - 布局感知提取：单栏保持一栏；双栏 PDF 正确拆成两栏且不交错行；DOCX 段落样式识别为章节；
  - 章节识别与预填：技能/项目/教育章节分别映射到对应字段；预填接口按章节返回内容；
  - 中文版本名通过 multipart 表单字段传递（不再放在 URL 里）。
  - AI 解析（Mock 模式）：`POST /parse` → 202 `PARSING` → 异步完成后 `DRAFT`，草稿写入模型结果，`model_call` 有成功记录；`READY` 版本重新解析后回到 `DRAFT`，再次确认恢复 `READY`；
  - 模型输出 JSON 提取（代码块/带说明文字）、非 JSON 返回空、原文佐证不在原文中会被丢弃。
  - 简历统一结构 resume.v4 与项目职责对象 {title, detail}：固定字段的 Prompt 约束、教育/工作/实习/证书预填、旧版字符串职责兼容、跨页顺序、右对齐日期与抬头的版面识别。
  - 模拟面试后端初版（Mock AI + H2 + 内存活动态存储）：选项/难度题量 8-10-12、用 DRAFT 简历创建 409、创建到 PLAN_READY、快照隔离、SSE 回答、连续追问 3 次后强制换题、说「不会」换题、提示每题一次 409、跳过、主动结束并归档 MySQL、`elapsed_seconds` 写入、严重素养 `CONDUCT_END` 提前结束、跨用户 404/未登录 401、删除已归档记录；PaceController 纯单元测试覆盖追问上限、方向非法、dontKnow/offTopic 与 SEVERE 结束条件。
  - 面试记录删除权限与 CSRF：`deleteRequiresOwnerAndCsrf`（MockMvc + H2 + 内存活动态，待运行）覆盖未登录 401、缺少 CSRF 403、他人 404 且原记录不变、活动态删除 204 后 GET 404、重复删除 404、归档删除后主表与 plan_item/turn/evaluation 子表清零。
- 模拟面试前端：新增 `stores/interviews.ts`、`utils/interview.ts`、`views/InterviewDetailView.vue`，重写 `views/InterviewListView.vue`；`api/http.ts` 增加 fetch + ReadableStream 的 SSE `streamPost`；路由新增 `/interviews/:id`（`interview-detail`）。构建通过，但尚未手工验证。
- 模拟面试前端「我的回答」乐观上屏：发送后立即在聊天区显示自己的回答（`sending` 灰显「已提交，等待评估…」）；服务端 SSE `error` 或请求异常时该条气泡保留并标红，气泡右下角提供「重试」（复用同一 `clientMessageId`，服务端会用已保存的回答重新评估）；参数校验等 4xx 未落库时移除气泡并把原文还回输入框。`chatTurns` 负责把服务端 `turns` 与本地乐观气泡按顺序合并渲染。
- 模拟面试面试室改为单栏对话面板（类似 DeepSeek）：对话记录与输入框合并在同一张卡片内——上方为可滚动的消息流，下方为固定输入区（圆角输入框 + 字数提示 + 发送按钮 + 免责说明），不再拆成上下两张卡片；面板高度随视口自适应（`calc(100vh - 220px)`），窄屏降级为自然高度。
- 模拟面试面试室固定对话高度：`.chat-shell` 使用固定 `height: calc(100vh - 220px)`（`min-height: 460px`），输出区 `.chat-input` 不随消息增长而被顶走；新消息只滚动 `.chat-log` 自身（不再调用 `scrollIntoView` 顶走整页），且用户上翻查看历史时不会被强行拉回底部，此时显示「↓ 回到底部」按钮；流式输出期间自动贴底。
- 删除面试记录：面试记录列表每条新增「删除」按钮（`InterviewListView.vue`）→ 二次确认（进行中会话额外提示会清除已作答内容）→ 调用 `DELETE /api/v1/interviews/{id}`（store `removeInterview`，204 无响应体）→ 成功后从列表移除；失败时错误显示在列表顶部；删除中禁用所有删除按钮并显示「删除中…」。
- 删除面试记录（详情页入口）：面试详情页「面试中」工具条与「已结束」页各新增删除按钮，二次确认后删除并跳回列表；删除与报告状态无关——报告模块尚未实现（`interview/` 包内无 report 代码），删除接口也不校验报告，进行中（Redis 活动态）与已结束（MySQL 归档）都能删除。
- 此前前端 `pnpm lint`、`pnpm typecheck`、`pnpm build` 全部通过；本轮接入模拟面试前端后 `pnpm build`（`vue-tsc --build && vite build`）通过（未重跑 lint / typecheck）。
- 通过真实 HTTP 请求（经 Vite 代理）验证完整链路：
  - 未登录 `/me` → 401，并下发 `XSRF-TOKEN`；
  - 注册 → 201；登录 → 204；`/me` → 200；修改资料 → 200；退出 → 204；退出后 `/me` → 401。
- 验证登录 Session 写入 Redis：
  - 登录后 Redis 出现 `deepinterview:session:sessions:<id>`（hash，TTL 约 12 小时）；
  - 退出后该键被删除。
- 已在真实 MySQL 上通过 HTTP 验证头像上传：上传后 `stored_file` 有记录、`app_user.avatar_file_key` 更新、头像接口返回 `image/png`；恢复默认后旧头像地址返回 404。
- 已在真实 MySQL（临时 8.0.29 实例）验证简历全流程，并已用真实 MiniMax 模型（`DeepSeek-Flash`，`https://api.minimax.cn/v1`）跑通 AI 解析：
  - Flyway V1/V2/V3 迁移成功，`resume.parse_error` 列已创建；
  - Flyway V4 迁移成功，`resume.sections_json` 列已创建并可正常回读；
  - 上传 PDF → 提取出原文 → `DRAFT`；
  - **双栏 PDF 验证**：左栏（教育背景 / 项目经历）读完再读右栏（技能 / 证书），没有交错；
    识别出 5 个章节且类别正确；自动预填出 `skills=[Java, Spring Boot, MySQL, Redis]`、
    1 个项目（名称/时间/职责齐全）、1 条教育经历；
  - `PUT draft` 保存结构化内容后 **MySQL JSON 列回读一致**（中文与嵌套数组均无乱码）；
  - 确认后为 `READY`；`READY` 版本可直接修改（`draft` 与 `confirmed` 同步、状态保持 `READY`），仅改名称不清空内容；复制新版本 `parent_id` 正确；
  - 删除版本后 `resume`、`stored_file` 记录与磁盘文件同步清理。
  - **AI 解析端到端**：中文粘贴文本 → 触发 AI 解析 → 约 4 秒完成 `DRAFT`，模型正确抽出 summary/skills/projects/achievements/workExperiences/educations/followupCandidates，还识别出「简历写 3 年经验但工作经历只有约 2 年」等追问风险；`model_call` 记录 `minimax / DeepSeek-Flash / resume.parse.v1 / 742→506 tokens / 3842ms / SUCCEEDED`；
  - **双栏 PDF 的 AI 解析**：上传得到 4 个章节 → AI 基于章节解析成功，项目角色/时间/职责/量化成果均正确，证据字段与原文一致。
  - **职责对象真实模型验证**：同一份 PDF 用 `resume.parse.v4` 重新解析，`duties` 输出为 `{title, detail}`：Asyncflow 得到 6 条（架构设计/数据库表设计/分表方案设计/性能调优/锁方案优化/任务排序优化），简单学 9 条，Bai API 7 条；`model_call`: 3111→3847 tokens, 17.9s。旧 `resume.v3` 的字符串职责读取时自动拆成 `{title, detail}`。
  - **真实 PDF 修复验证**（`个人简历v1.pdf`）：原先两页 y 坐标混排、右对齐日期被当成第二栏，导致原文交错、姓名/联系方式丢失；修复后 `columnCount=1`、6 个章节正确（OTHER / EDUCATION / SKILL / PROJECT / AWARD / SUMMARY），预填得到姓名何文斌、手机号、邮箱、厦门理工学院/软件工程/全日制本科、3 个项目、技能与蓝桥杯证书。再用真实 MiniMax 解析该 PDF，输出统一结构：3 个项目（职责/技术栈/量化成果齐全）、1 条教育经历、38 项技能、1 条证书、6 条追问线索（`model_call`: 3007→3412 tokens, 15.5s）。
- 无头浏览器确认登录页已渲染邮箱/密码表单。
- 面试后端自动化测试使用 `app.interview.store=memory` 的内存活动态实现与 H2；未连接真实 Redis 做自动化测试。
- **版本直接修改 + 10 份上限（2026-12-15，真实 MySQL 实时验证）**：临时 8081 后端（`AI_MODE=mock`）通过 HTTP 验证：新用户 quota 为 0/10；文本创建 → 保存草稿 → 确认 `READY` → 直接 `PUT /draft` 返回 200 且状态仍为 `READY`、`draft` 与 `confirmed` 同步、仅改名称不清空内容；连续创建到 10 份后第 11 份文本创建与复制新版本均返回 409（`limit=10`），删除一份后可以继续创建并重新到 10 份；测试简历已清理（quota 回到 0/10）。验证后已用新代码重启 8080 后端。

### 4.2 尚未验证

- 已在临时 MySQL 8.0.29 实例上执行 `sql/init.sql`（10 张表）和 Flyway V1+V2 迁移（含 `flyway_schema_history` 共 11 张表），并验证了注册、登录、`/me`、退出完整流程；尚未在正式的 MySQL 8.4 实例上验证；
- Docker Compose 启动（本机未安装 Docker）；
- 真实模型在长时间/高并发下的表现与限流（目前只做了单次顺序调用验证）；
- 生产 HTTPS、反向代理、跨域 CSRF 场景；
- 邮箱验证码、找回密码（尚未实现）。
- 模拟面试前端尚待浏览器手动验证（配置 → 计划 → 开始 → SSE 流式 → 提示/跳过/结束 → 报告占位动画）；且模拟面试尚未做真实 MySQL+Redis 的端到端验证（V5 迁移、Redis 活动态、SSE 网络流式、真实模型计划/评估/发言）。

## 5. 已知问题与技术债

1. **Redis 版本较老**：3.2.100 已停止维护，基础 Session 读写已验证可用；部署到 Linux 时建议换 Redis 7.x/8.x，并加密码、只监听内网。
2. **Redis 启动方式**：本机 Windows 服务启动失败（需要管理员权限），目前是手动启动 `redis-server.exe` 进程；重启电脑后需重新启动 Redis。
3. **运行环境只使用 MySQL**：本机 `D:\Dev\Redis-windows-x64-3.2.100` 的 Redis 以及本机 MySQL 需要先启动；手动执行 `sql/init.sql` 后，应用启动时 Flyway 会自动把已有表基线化为版本 2，再自动应用 V3 至 V5。
4. **数据库迁移脚本是开发期版本**：`V1__create_app_user.sql` 已从 GitHub 字段改为邮箱 + 密码字段；如果曾在真实 MySQL 上执行过旧版脚本，需要清库重新初始化。
5. **WebP 仅校验文件头与大小**：JDK 自带 ImageIO 不解码 WebP，PNG/JPEG 会额外解码校验内容与尺寸；WebP 暂不做像素尺寸校验。
6. **简历有两种解析结果**：规则预填（自动，确定性）与 AI 解析（手动点按钮触发、异步）。AI 解析会**覆盖当前草稿**，落库前仍需用户确认；解析失败时保留规则预填，不丢失内容。
7. **统一输出结构为 resume.v4**：字段：姓名、手机号、邮箱、出生日期、居住地、教育经历（学校/专业/时间/学历）、工作经历（公司/岗位/起止时间/描述，含实习 `type=INTERNSHIP`）、项目经历（职责为 `{title, detail}` 对象数组）、技能、证书；另有 summary 与 followupCandidates 两个辅助字段。详见 [resume-schema.md](resume-schema.md)。旧版（v1/v2/v3）已确认版本不会自动改写结构，重新上传/重新解析后生成 v4；旧字符串职责读取时自动转成 `{title, detail}`。
8. **版面分析是启发式的**：双栏靠行起始横坐标聚类识别（要求一栏有足够文字量且纵向铺开，避免把右对齐日期/居中抬头当栏），遇到「跨栏表格」「文字框」「图文混排」等版式可能判断不准；此时用户可在章节面板里手动指定归属。
9. **本机 JDK 缺少 `Stream.mapToFloat`**：`D:\ProgramFiles\Java\jdk-17` 的 `java.util.stream.Stream` 只有 `mapToInt/mapToLong/mapToDouble`（非标准镜像），代码统一使用 `mapToDouble`。
10. **测试库与生产库的 JSON 列类型不一致**：H2 的 `JSON` 类型读回时会规范化成带引号的字符串，测试库改用 `CLOB`，MySQL 仍为 `JSON`；该差异已在真实 MySQL 上单独验证通过。
11. **AI 解析任务在进程内线程池执行**：`@Async` + `resumeParseExecutor`，没有持久化任务表；进程重启后处于 `PARSING` 的简历会一直停在解析中（需要重新触发）。
12. **`model_call.estimated_cost` 只是粗估**：按每 token 固定单价 0.000002 计算，不是真实计费；真实单价变化需调整。
13. **真实模型未做限流**：每个用户每分钟调用次数限制尚未实现（`A-05`）。
14. **提示中不包含邮箱验证码/找回密码**：注册不验证邮箱真实性；后续需要接入 SMTP（或第三方邮件服务）。
15. **未初始化 Git 仓库**：`.gitignore` 已准备，但还没有 `git init`、提交记录、远程仓库、CI。
16. **文档图示需同步**：`docs/diagrams/` 中登录时序图和总体架构图仍是旧的 GitHub OAuth 版本，需在后续更新为邮箱登录 + Redis Session 版本。
17. **README 的演示材料尚未准备**：截图、演示视频、部署文档等还没有做。
18. **模拟面试为前后端初版**：浏览器页面、真实模型、Redis 活动态未实测；`POST /interviews/{id}/plan` 失败重试、计划生成失败分支、SSE 断线恢复尚无自动化用例；`maxModelCalls`/`maxTokens` 只写入 budget 并记录调用，尚未在超限时强制收尾。
19. **requirements.md / system-design.md 的时间预算旧条款未同步**：当前实现按《interview-development-plan.md》的按大纲流程（无时间上限）；文档里的 15/30/45 时长表、WRAPPING_UP/TIME_UP、按时间预算逻辑已过时，需同步修订。
20. **V5 迁移尚未在真实 MySQL 上执行**：测试库已补面试四张表；部署升级时会自动跑 V5（含删除 model_call.session_id 外键）。

## 6. 下一步计划（建议顺序）

1. **模拟面试前端手动验收与修正**：按 `docs/interview-development-plan.md` §14.2 在浏览器验证配置/计划/面试室/报告占位/恢复；
2. **模拟面试真实验证与补强**：真实 MySQL+Redis+V5、真实模型计划/评估/发言、SSE 断线恢复、计划失败重试、模型调用/token 安全上限；
3. **“报告分析”模块**：逐轮评估、证据校验、异步报告生成、报告页与历史列表（当前面试结束页先展示报告生成占位动画）；
4. **AI 编排层补齐**：限流、`PARSING` 状态超时恢复；
5. **工程化**：`git init` 与首次提交、GitHub Actions、Docker 镜像、线上部署与 HTTPS、更新文档图示与演示材料。

## 7. 启动方式速查

```powershell
# 1. 启动 Redis
cd D:\Dev\Redis-windows-x64-3.2.100
.\redis-server.exe .\redis.windows.conf

# 2. 启动后端（需先配置好 MySQL，且 Redis 已启动）
cd D:\Code\DeepInterview
.\mvnw.cmd spring-boot:run

# 3. 启动前端
cd D:\Code\DeepInterview\frontend
pnpm dev
```

打开 http://localhost:3000，注册邮箱账号即可使用。
