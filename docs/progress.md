# DeepInterview 开发进度

> 更新时间：2026-12-22  
> 当前阶段：v0.1 功能初版完成——用户中心、我的简历、模拟面试、报告分析、个人模型接入、知识树与掌握度联动均已实现；Git 已提交并推送，GitHub Actions CI 绿；待真实 MySQL + Redis + 真实模型端到端手动验收，部署与 PDF 导出待做。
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
| 模拟面试 | 🟡 前后端初版 | 选项/异步计划/简历快照/状态机/SSE 回答/评估决策/追问上限/素养提前结束/Redis 活动态 + MySQL 归档已实现；**评估升 interview.eval.v2（rubricHits 逐点命中，写 hit/missed 两列）**；**创建可选知识树（V9），计划升 interview.plan.v2：候选池出题 + knowledgePointCode 校验绑定 knowledge_node_id**；前端配置页含选树 + 面试室 + SSE 消费；未在真实 MySQL+Redis+真实模型上验证 |
| 报告分析 | 🟡 初版 + 聚合路径 | 后端：逐题分析 → 汇总的持久任务、服务端证据校验、`report`/`report_job`/`report_job_step` 三表、报告接口与补偿扫描；**评估全部为 v2 时走聚合路径：`EvaluationAggregator` 纯 Java 聚合命中/漏报/证据 → 批量表达 1 次 → 汇总 1 次（`question-batch` 步骤缓存），v1 回退旧逐题路径**；报告成功后生成知识证据并重算掌握度；详情含 knowledge 区块。前端：报告历史页 + 详情页（文字描述版）。**未在真实 MySQL + 真实模型下验证；PDF 导出待做** |
| AI 模型接入 | ✅ 已接入简历解析、面试计划/评估/面试官 | `AiClient` 增加 `stream`；`MockAiClient` 按 purpose 返回模拟面试 JSON/文本；DeepSeek-Flash（MiniMax）简历解析真实调用已跑通；`model_call` 记录用量 |
| 个人模型接入（多供应商） | 🟡 初版已实现 | 个人中心供应商卡片墙（7 个预置 + 自定义）、AES-GCM 加密入库、5 个接口、`AiClientRouter` 全站路由、入口前置校验（简历解析/创建面试/计划重试/开始面试/报告补建与重试）；Mock + H2 自动化通过，未在真实 MySQL / 真实模型下验证 |
| 知识（专业知识 + 知识复习合并页） | ✅ 前后端初版 | V8 `skill_tree`/`knowledge_node` + 内置 Java 后端树（12 模块 100 知识点）；`GET /skill-trees`、`GET /skill-trees/{id}`；V10 掌握度两表 + 证据/掌握度服务 + 复习接口（`/review/overview`、`/review/nodes/{id}`）。前端合并为单页 `/knowledge`（导航「专业知识」，与其他导航项统一为四个字）：知识地图视图（模块侧边栏 + 节点浏览）/ 掌握度复习视图（覆盖度统计 + 模块卡片网格，节点按风险排序）切换；统一节点弹窗（别名 + 动态字段 + 掌握度 + 证据来源跳报告）；旧 `/review` 重定向到 `/knowledge?tab=review`；**待真实环境手动验证**；AI 生成自定义树待做 |
| Git / CI / 部署 | 🟡 仓库与 CI 已完成 | 已 `git init` 并推送到 GitHub（`zimucode/deep-interview`）；GitHub Actions CI 绿（后端 `mvn test`，前端 lint / typecheck / build）；README、架构图与界面截图已就绪；Docker 镜像、线上部署、HTTPS 待做 |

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
| DELETE | `/api/v1/interviews/{id}` | ✅ | 删除进行中的 Redis 活动态或已归档记录（同时级联清理报告与任务） |
| GET | `/api/v1/reports` | ✅ | 报告历史列表：本人已结束面试 + 报告状态、完整性说明、是否可重试 |
| GET | `/api/v1/reports/{sessionId}` | ✅ | 报告详情：整体摘要、技术四维、职业行为观察、逐题分析、优先改进项、证据引用；无报告时补建任务 |
| POST | `/api/v1/reports/{sessionId}/retry` | ✅ | 报告生成失败后重试（202），复用同一条任务 |
| GET | `/api/v1/ai-providers` | ✅ | 本人模型接入配置列表：provider/baseUrl/model/status/isActive/lastTestedAt/hasKey，不含 Key |
| PUT | `/api/v1/ai-providers/{provider}` | ✅ | upsert 模型配置；编辑时 `apiKey` 为空沿用旧密文，新建时必填；保存后 status=`UNVERIFIED` |
| DELETE | `/api/v1/ai-providers/{provider}` | ✅ | 删除配置；删除默认时自动把最近更新的一条顺延为默认 |
| POST | `/api/v1/ai-providers/{provider}/test` | ✅ | 探活调用（`CONFIG_TEST`，system「回复 ok」，maxTokens=8）并写 `model_call`；成功 `CONNECTED`、失败 `FAILED` 并返回脱敏摘要 |
| POST | `/api/v1/ai-providers/{provider}/activate` | ✅ | 事务内锁用户行并清空本人其他默认后设为默认 |
| GET | `/api/v1/skill-trees` | ✅ | 可用知识树列表（方向、层级、名称、来源、状态） |
| GET | `/api/v1/skill-trees/{id}` | ✅ | 知识树详情：节点树（层级、编码、别名、动态字段、排序） |
| GET | `/api/v1/review/overview` | ✅ | 掌握度复习总览：覆盖度统计、按模块聚合的节点掌握度与风险排序 |
| GET | `/api/v1/review/nodes/{nodeId}` | ✅ | 单个知识点的掌握度、证据来源（关联报告/面试）与历史记录 |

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
- 个人模型接入：7 个预置供应商 + 自定义；每用户每供应商一条配置；保存后未测试/修改后为 `UNVERIFIED`、测试通过为 `CONNECTED`、失败为 `FAILED`；`is_active` 每用户至多一个，由事务 + 用户行锁保证，删除默认后顺延最近更新的一条。
- 用户级 API Key 用 AES-GCM 加密入库（base64(iv+密文)），主密钥 `AI_CONFIG_MASTER_KEY` 仅从环境变量读取；响应只返回 `hasKey`，编辑留空沿用旧密文。缺少/错误主密钥返回明确 ProblemDetail（503）。
- 模型调用路由优先级：`AI_MODE=mock` 的 MockAiClient > 用户默认供应商（按 `id+updated_at` 缓存 ChatClient）> 应用级 `AiClient` 可选回落。简历解析、面试出题/评估、报告均已改走 `AiClientRouter`。
- 异步模型入口前置校验：`POST /resumes/{id}/parse`、`POST /interviews`（含 `POST /interviews/{id}/plan` 重试）、`POST /reports/{sessionId}/retry`（及无报告时补建任务的入口）在无任何可用模型时返回 409 ProblemDetail，提示「请先在个人中心接入模型」。

### 2.3 前端页面

| 页面 | 状态 | 说明 |
|---|---|---|
| 登录 / 注册页 `/login` | ✅ | 邮箱 + 密码表单，支持登录与注册切换、错误提示 |
| 总览页 `/` | ✅ 已重设计 | 大字标题 + 当前状态面板（已完成面试数、知识覆盖度分段条）+ 四格数据条 + 编号工作流索引（01~05），数据实时来自 interviews/reports/resumes/review 四个 store |
| 用户中心 `/profile` | ✅ 已完成 | 头像预览/上传/替换/恢复默认、显示名与简介编辑、账号信息；**模型接入卡片墙**（7 个预置 + 自定义、添加/编辑弹窗、状态与默认徽标、测试/设为默认/删除、Key 不回显） |
| 我的简历 `/resumes` | ✅ 已完成 | 列表 + 上传（文件/粘贴文本）+ 状态标签 + 用量（已用/上限）+ 删除 + 复制新版本；到达上限时禁用上传/复制并提示 |
| 简历详情 `/resumes/:id` | ✅ 已完成 | 左原文右结构化表单，章节面板，**AI 解析按钮 + 解析中状态轮询**，所有版本均可编辑；可用版本显示「保存修改」，草稿版本显示「保存草稿 / 确认保存」 |
| 模拟面试 `/interviews` | ✅ 初版 | 方向/难度/READY 简历选择、题量与配比预览、面试记录列表（进行中/已结束）；创建接口后进入详情页 |
| 模拟面试 `/interviews/:id` | ✅ 初版 | 计划生成中轮询、计划预览与开始、文字面试室（SSE 流式、已用时、提示/跳过/结束、重试）、结束后报告生成占位加载动画 |
| 报告分析 `/reports` | ✅ 初版 | 报告历史列表（状态、完整性、可重试）+ 详情页（整体摘要、技术四维、职业行为观察、逐题分析、改进项、证据引用、知识掌握情况区块） |
| 专业知识 `/knowledge` | ✅ 初版 | 知识地图 / 掌握度复习双视图切换；统一节点弹窗；旧 `/review` 重定向到 `/knowledge?tab=review` |

- 路由守卫：未登录访问受保护页面跳转 `/login`，登录后回到原来要访问的页面；
- 页面顶部导航：总览 / 我的简历 / 模拟面试 / 报告分析 / 专业知识 / 个人资料 + 当前用户 + 退出登录；
- 全站确认弹窗：11 处 `window.confirm` 已替换为统一组件（`stores/confirmDialog.ts` 单例 + `ConfirmDialog.vue`，遮罩模糊、淡入上浮、Esc/Enter 快捷键、危险操作红色确认按钮）；
- 无自定义头像时显示显示名/邮箱首字符的圆形占位；顶部头像与用户中心同步更新。
- 头像存储目录由 `APP_STORAGE_DIR` 配置，默认 `uploads/`；文件元数据记录在 `stored_file`，`app_user.avatar_file_key` 指向当前头像键。

### 2.4 数据与 Redis

- `app_user` 表：`id`、`email`（唯一）、`password_hash`、`display_name`、`bio`、`avatar_file_key`、时间字段；
- Flyway 脚本：`V1__create_app_user.sql` 至 `V10__add_knowledge_mastery.sql`（V5 归档字段；V6 `report_job_step`；V7 `user_ai_provider`；V8 知识树两表；V9 面试—知识节点绑定；V10 报告知识证据与用户掌握度）；
- MySQL 建库建表脚本位于 `sql/init.sql`；自动化测试使用 H2 内存库（测试脚本已改为可重复执行：外键随建表声明、种子数据「不存在才插入」）；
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

- **2026-12-22 全量回归（提交前检查）**：后端 `./mvnw test` **87 个用例，0 失败，0 错误，1 skipped**（`SpringAiClientLiveTest` 未设置 `AI_API_KEY` 时跳过）；前端 `pnpm lint` / `pnpm typecheck` / `pnpm build` 全部通过；GitHub Actions CI 两次任务（后端 JDK 17、前端 Node 24 + pnpm）均绿色。
- 本次修复：测试库脚本原先在共享命名内存库上被每个上下文重复执行，种子 `INSERT` 与末尾 `ALTER TABLE ADD CONSTRAINT` 会第二次冲突导致 47 个 ApplicationContext 加载失败；已改为种子幂等插入、外键随建表语句内联。
- 后端 `.\mvnw.cmd test`（2026-12-17，个人模型接入交付后）：**87 个测试，0 失败，1 skipped**（`SpringAiClientLiveTest` 在未设置 `AI_API_KEY` 环境变量时跳过）；本轮新增个人模型接入 17 个用例，覆盖：
  - 加密解密往返、错误主密钥/损坏密文解密失败、缺失或非法主密钥提示且不泄露 Key；
  - upsert 留空 Key 沿用旧密文、保存后状态重置 `UNVERIFIED`、Mock 测试连接写 `CONFIG_TEST` 的 `model_call`；
  - `is_active` 全用户唯一、默认顺延到最近更新配置、删除默认后自动顺延、非默认删除不影响默认；
  - DTO 序列化与列表响应不包含明文/密文/encryptedApiKey 字段、归属隔离与未登录 401；
  - `AiClientRouter` 三级优先级（mock > 用户默认 > 应用级）、`requireConfigured` 的 mock 放行/应用级 Key 放行/用户默认放行/无配置引导；
  - real 模式缺少 `AI_CONFIG_MASTER_KEY` 时保存与测试连接返回 503 ProblemDetail；
  - 无个人配置且无应用级 Key 时，简历解析、创建面试、手动重试报告三个入口都返回 409 引导，且不启动任务。
  - 其他既有测试（用户、简历、面试、报告等）继续全绿。
- 前端 `pnpm lint` / `pnpm typecheck` / `pnpm build`（2026-12-22）全部通过；此前 `pnpm typecheck`（`vue-tsc --build`）通过。
- 个人模型接入使用 H2 + Mock AI 验证；没有在浏览器手动点击卡片墙，也没有连接任何真实供应商进行探活。
- 此前验证记录（保留）：后端 63/70 测试阶段、真实 MySQL 8.0.29 上的简历与面试初版验证见下方各条。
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
- 模拟面试前端尚待浏览器手动验证（配置 → 计划 → 开始 → SSE 流式 → 提示/跳过/结束 → 报告状态）；且模拟面试尚未做真实 MySQL+Redis 的端到端验证（V5 迁移、Redis 活动态、SSE 网络流式、真实模型计划/评估/发言）。
- **报告分析初版尚未在真实环境验证**：迁移已在真实 MySQL 执行（Flyway V6 记录成功）；报告的逐题分析与汇总只跑过 Mock AI；真实模型下的证据校验命中率、报告质量、生成耗时都未实测；PDF 导出未实现。
- 报告生成任务的「领取租约」只做了进程内判断（`status=PENDING` 原子更新 + 版本号），未做多实例压力验证；`SKIP LOCKED` 尚未使用（H2 测试环境不验证真行锁）。
- **个人模型接入 1.1 尚未真实验证**：迁移已在真实 MySQL 执行（Flyway V7 记录成功）；`AiClientRouter` / `UserAiClientFactory` 构造出的真实 ChatClient 未对任何真实供应商发起过请求；各供应商的 `max_tokens` 上限、模型名示例、Base URL 兼容性待实测；卡片墙和弹窗未在浏览器手动验证。
- **知识树与掌握度链路尚未真实验证**：迁移与内置种子已在真实 MySQL 执行（Flyway V8/V9/V10 记录成功，1 棵内置树、12 模块 100 知识点）；真实模型下报告生成的知识证据落库、掌握度两档规则（单场≤初步掌握、≥2 场才已掌握）、复习总览与节点详情均只在 Mock + H2 下验证过；专业知识页与复习视图未在浏览器手动验证。
- 本轮在 Mock 模式下验证测试连接（`model_call` 的 provider/model 为 mock-model）；未验证真实模型的 `CONNECTED/FAILED` 状态转换，也未验证应用级 Key 兜底的真实调用。

## 5. 已知问题与技术债

1. **Redis 版本较老**：3.2.100 已停止维护，基础 Session 读写已验证可用；部署到 Linux 时建议换 Redis 7.x/8.x，并加密码、只监听内网。
2. **Redis 启动方式**：本机 Windows 服务启动失败（需要管理员权限），目前是手动启动 `redis-server.exe` 进程；重启电脑后需重新启动 Redis。
3. **运行环境只使用 MySQL**：本机 `D:\Dev\Redis-windows-x64-3.2.100` 的 Redis 以及本机 MySQL 需要先启动；手动执行 `sql/init.sql` 后，应用启动时 Flyway 会自动把已有表基线化为版本 2，再自动应用 V3 至 V7。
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
15. **Git 仓库与 CI 已就绪**：代码已提交并推送到 GitHub（`zimucode/deep-interview`），GitHub Actions 在 push/PR 时跑后端测试与前端 lint/typecheck/build；后续新增功能需要同步补测试，保持 CI 绿色。
16. **文档图示需同步**：`docs/diagrams/` 中登录时序图和总体架构图仍是旧的 GitHub OAuth 版本，需在后续更新为邮箱登录 + Redis Session 版本；新的六层架构总览见 `docs/diagrams/architecture-overview.png`。
17. **README 演示材料已准备**：README 已重写，含功能说明、7 张界面截图（`docs/images/`）、架构图、快速开始、配置与测试说明；演示视频仍待补。
18. **模拟面试为前后端初版**：浏览器页面、真实模型、Redis 活动态未实测；`POST /interviews/{id}/plan` 失败重试、计划生成失败分支、SSE 断线恢复尚无自动化用例；`maxModelCalls`/`maxTokens` 只写入 budget 并记录调用，尚未在超限时强制收尾。
19. **requirements.md / system-design.md 的时间预算旧条款未同步**：当前实现按《interview-development-plan.md》的按大纲流程（无时间上限）；文档里的 15/30/45 时长表、WRAPPING_UP/TIME_UP、按时间预算逻辑已过时，需同步修订。
20. **V5 迁移尚未在真实 MySQL 上执行**：测试库已补面试四张表；部署升级时会自动跑 V5（含删除 model_call.session_id 外键）。
21. **报告分析为初版（文字描述）**：报告内容是结构化 JSON，前端按段落展示；最终版的 PDF 导出未做（计划复用 `ReportContent` 结构 + 已有的 PDFBox 3.0.4）。报告的证据引用由服务端校验（引用必须能在候选人原话里找到），但技术维度分数的合理性目前依赖模型 + 规则「无证据不给分」，没有人工复核环节。
22. **V6 迁移新增 `report_job_step`**：把逐题分析与整体汇总拆成可独立重试的步骤；该迁移尚未在真实 MySQL 上执行。
23. **V7 迁移新增 `user_ai_provider`**：每用户每供应商一条、`is_active` 唯一性由服务层事务 + 用户行锁保证；迁移已在真实 MySQL 执行，真实供应商调用尚未验证。
24. **用户级模型客户端是进程内缓存**：`UserAiClientFactory` 按 `配置 id + updated_at` 缓存；多实例部署时各实例会在下次调用按最新配置重建，旧客户端由本进程清理。真实供应商的流式输出、超时与错误脱敏待实测。
25. **应用级模型回落仅作开发兜底**：应用级 Key 只来自环境变量；`AI_MODE=real` 且既无个人默认配置也无应用级 Key 时，简历解析、创建面试、手动重试报告等入口返回 409 引导（非静默失败）。Mock 模式始终放行。
26. **个人模型配置只支持每个供应商一条（含 CUSTOM）**：同一供应商再次保存是覆盖编辑，不支持保存多个端点；删除即删除加密 Key，需重新填写。
27. **新模块测试覆盖不足**：review / skilltree 模块 0 测试；interview 37 个主代码文件仅 2 个测试文件，report 35 个仅 3 个；状态机流转、报告聚合、掌握度重算等核心路径主要靠 Mock + 手动验证。
28. **`InterviewService` 偏臃肿**：1105 行、56 个方法，同时承担状态机、SSE 推送、模型调用与重试、评估校验、归档落库与 DTO 转换；前端 `InterviewDetailView.vue`（1255 行）、`ProfileView.vue`（1075 行）同样偏大，建议后续拆分。
29. **并发锁仅为 JVM 内锁**：`InterviewService` 用 `synchronized(locks.get(id))` 做单场面试互斥，多实例共用 Redis 时不跨节点；`locks` Map 只增不删。当前按单实例自托管使用，部署多实例前需改分布式锁或在文档中明确限制。
30. **测试库共享内存状态**：H2 命名内存库 + `DB_CLOSE_DELAY=-1`，各测试上下文共享数据；脚本已做到可重复执行，但仍存在用例顺序依赖的隐患，更稳的做法是每个上下文独立建库。

## 6. 下一步计划（建议顺序）

1. **真实环境端到端验收（本轮优先）**：迁移已应用到真实 MySQL；启动 Redis、接入真实供应商，浏览器走通「简历 → 选树面试 → 报告 → 专业知识/复习掌握度」全链路；
2. **补核心路径测试**：面试状态机流转、报告聚合路径、掌握度重算与删除级联；CI 保持绿色；
3. **模拟面试真实验证与补强**：真实 Redis 活动态、SSE 断线恢复、计划失败重试、模型调用/token 安全上限；
4. **报告分析质量校准**：真实模型下证据校验命中率与报告质量，用虚构样本校准 Prompt；
5. **报告导出 PDF**：复用 `ReportContent` 结构，用已有 PDFBox 生成可下载的 PDF 版本；
6. **代码拆分与工程化**：拆分 `InterviewService` 与两个大型前端视图；Dockerfile、Compose 全栈、Nginx 反代 + HTTPS；Redis 升级到 7.x/8.x；更新旧版时序/架构图示。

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
