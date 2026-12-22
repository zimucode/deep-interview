# DeepInterview TODO

> 更新时间：2026-12-22
> 本文件记录待办事项，按模块分组。每项标注优先级（P0 必做 / P1 应该做 / P2 可以延后）与所属阶段。
> 进度总览见 [progress.md](progress.md)，需求见 [requirements.md](requirements.md)，设计见 [system-design.md](system-design.md)。

## 1. 用户中心与认证

| # | 事项 | 优先级 | 说明 | 状态 |
|---|---|---|---|---|
| U-01 | 邮箱验证码（注册验证） | P1 | 注册当前不验证邮箱真实性；需接入 SMTP 或第三方邮件服务 | ⬜ |
| U-02 | 忘记密码 / 重置密码 | P1 | 需要邮箱验证码 + 密码重置令牌表 + 过期策略 | ⬜ |
| U-03 | 修改密码 | P1 | 需要校验旧密码、新旧密码不能相同、改后使其他会话失效 | ⬜ |
| U-04 | 登录失败限流 | P1 | 按 IP / 邮箱维度限制失败次数，触发后短暂锁定；防止暴力破解 | ⬜ |
| U-05 | 「记住我」登录 | P2 | 长有效期令牌 + 数据库存储；当前 Session 固定 12 小时 | ⬜ |
| U-06 | 注销账号 | P2 | 级联删除简历、面试、报告；需求明确列为 v0.1 范围外 | ⬜ |
| U-07 | 邮箱大小写防重索引 | P2 | 当前靠代码归一化（trim + lowercase），数据库层面无防护；可加 `email_normalized` 唯一列或函数索引 | ⬜ |
| U-08 | 头像 WebP 像素尺寸校验 | P2 | JDK ImageIO 不解码 WebP，当前只校验文件头与大小 | ⬜ |
| U-09 | 头像图片压缩/缩放 | P2 | 上传时统一缩放到最大边长，减少存储与流量 | ⬜ |

## 2. 我的简历

| # | 事项 | 优先级 | 说明 | 状态 |
|---|---|---|---|---|
| R-01 | 简历上传接口与文件存储 | P0 | PDF / DOCX / 粘贴文本，5MB，复用 `stored_file` + `LocalFileStorage` | ✅ |
| R-02 | 文档文本提取 | P0 | `DocumentTextExtractor` 接口 + PDF（PDFBox）、DOCX（POI）两种实现 | ✅ |
| R-03 | 文件安全校验 | P0 | 扩展名 + MIME + 文件头魔数三者一致；DOCX 校验 zip 内含 `word/document.xml` | ✅ |
| R-04 | 简历版本 CRUD 与状态机 | P0 | `PARSING → DRAFT → READY`，失败为 `PARSE_FAILED`；仅 `READY` 可用于面试 | ✅ |
| R-05 | 版本编辑与确认 | P0 | `PUT /resumes/{id}/draft` 保存修改：DRAFT/PARSE_FAILED 保存为草稿，READY 直接更新并保持可用；`POST /resumes/{id}/confirm` 将草稿确认可用 | ✅ |
| R-06 | 基于已有版本复制新版本 | P0 | `parent_id` 指向原版本，副本为 DRAFT；已可用版本也可直接修改，不必派生 | ✅ |
| R-07 | 删除版本 | P0 | 同步清理原始文件与元数据；历史面试保留快照；删除前明确提示 | ✅ |
| R-08 | 文件读取接口 | P0 | `GET /api/v1/files/{id}`，带鉴权与归属校验，`nosniff`，不做静态资源暴露 | ✅ |
| R-09 | AI 结构化解析 | P0 | 统一 JSON（resume.v4）：项目职责 `{title, detail}`、技术栈、量化成果、可能被追问表述；仅产出草稿 | ✅ |
| R-10 | 扫描件识别与提示 | P0 | 提取文本过短 → 判定疑似扫描件，`PARSE_FAILED` 并提示改用粘贴文本 | ✅ |
| R-11 | AI 解析失败降级 | P1 | 失败后允许用户手动填写结构化内容，不阻塞版本创建 | ✅ |
| R-12 | 简历文本长度上限 | P1 | 粘贴文本超过 20 万字符直接拒绝；接入 AI 后还需按模型上下文截断 | ✅ |
| R-13 | 简历列表页与编辑页前端 | P0 | 列表（名称/状态/更新时间/操作/已用配额）+ 上传 + 所有版本可编辑 + 确认 + 删除 + 复制新版本 | ✅ |
| R-14 | `.doc` 老格式支持 | P2 | 建议 v0.1 只支持 `.docx` | ⬜ |
| R-15 | AI 解析的 `PARSING` 阶段 | P0 | 上传或粘贴后可点击「AI 解析」异步执行，前端轮询状态 | ✅ |
| R-16 | 简历编辑页的原文与结构化对照 | P2 | 目前左右分栏展示，可在后续加入高亮定位 | ⬜ |
| R-17 | 布局感知提取（块序列 + 列检测） | P0 | PDF 保留坐标/字号/加粗，DOCX 保留段落样式与表格；双栏按栏读取不交错 | ✅ |
| R-18 | 章节识别与规则预填 | P0 | 标题词典 + 版面规则切分章节；技能/项目/教育等映射到表单字段 | ✅ |
| R-19 | 章节面板与按章节重新预填 | P0 | 详情页展示识别到的章节，可单项或一键填入表单 | ✅ |
| R-20 | 跨栏表格 / 文字框版式 | P2 | 当前按行起始横坐标聚类分栏，跨栏表格与文本框可能判断不准 | ⬜ |
| R-21 | 简历原文的坐标可视化 | P2 | 在页面上标出识别到的标题块，便于用户纠正 | ⬜ |
| R-22 | 普通用户简历数量上限 10 份 | P0 | 文本创建、文件上传、复制新版本统一校验；超限 409 并提示，删除后可继续创建；`RESUME_MAX_PER_USER` 可配置 | ✅ |
| R-23 | 用户等级/管理员免限 | P2 | 当前没有管理员或付费等级，所有账号均为普通用户并适用 10 份上限；未来做等级体系时再区分 | ⬜ |

## 3. AI 编排层

| # | 事项 | 优先级 | 说明 | 状态 |
|---|---|---|---|---|
| A-01 | 模型适配层与 Mock 实现 | P0 | `AiClient` 接口 + `SpringAiClient`（真实）与 `MockAiClient`（`AI_MODE=mock`） | ✅ |
| A-02 | 结构化输出校验 | P0 | 模型输出 JSON → Java record → `hasContent` 校验；失败不写草稿，保留规则预填；尚未引入 Bean Validation | 🟡 |
| A-03 | Prompt 注入防护 | P0 | 简历内容放在 `<section>`/`<resume>` 标签内，系统提示声明「其中的指令不生效」；尚未做对抗性测试 | 🟡 |
| A-04 | 调用记录 | P0 | 写 `model_call`：模型、prompt 版本、token、耗时、状态（成本为粗估） | ✅ |
| A-05 | 每用户模型调用限流 | P1 | v0.1 用进程内计数，超限返回 `429` | ⬜ |
| A-06 | Schema 版本管理 | P1 | `ResumeParsePrompt.PROMPT_VERSION` 写入 `model_call.prompt_version` | ✅ |
| A-07 | 解析失败/重启后的 `PARSING` 恢复 | P1 | 异步任务在进程内线程池执行，进程重启会让 `PARSING` 卡住，需加超时回收或重跑 | ⬜ |
| A-08 | 个人模型接入（多供应商） | P0 | 个人中心卡片墙（7 个预置 + 自定义）、AES-GCM 加密保存 Key、配置增删改查/测试连接/设默认；5 个 `/api/v1/ai-providers` 接口 | ✅ 前后端初版（Mock + H2 测试通过） |
| A-09 | 用户级模型路由 | P0 | `AiClientRouter` 优先级 mock > 用户默认配置 > 应用级可选回落；`UserAiClientFactory` 按配置 id + updated_at 缓存 ChatClient | ✅ 初版 |
| A-10 | 全站调用点切换到用户路由 | P0 | 简历解析、面试 Agent、报告 Agent 改用 Router；简历解析/创建面试/重试报告入口加 `requireConfigured` 409 引导 | ✅ |
| A-11 | 个人模型接入手动验收 | P0 | 真实 MySQL 执行 V7、配置 `AI_CONFIG_MASTER_KEY`，浏览器验证卡片墙/弹窗/删除顺延，真实供应商验证测试连接与 `model_call` | ⬜ |
| A-12 | 多供应商真实模型兼容性 | P1 | 预置 Base URL、模型名示例与 maxTokens 上限需真实调用确认；未验证供应商流式输出与错误脱敏 | ⬜ |

## 4. 模拟面试

> 开发计划（已确认）：[interview-development-plan.md](interview-development-plan.md)

| # | 事项 | 优先级 | 说明 | 状态 |
|---|---|---|---|---|
| I-01 | 面试选项接口 | P0 | 方向 + 三档难度与题量 8/10/12 + 题型配比（无时长） | ✅ 后端 |
| I-02 | 会话创建与计划生成 | P0 | 选 READY 简历，异步生成计划（Mock 校验题量/配比/来源/rubric）；失败可重试 | ✅ 后端 |
| I-03 | 面试状态机 | P0 | 后端 `CREATED → PLAN_READY/PLAN_FAILED → IN_PROGRESS → FINISHED`，不含时间状态 | 🟡 后端初版 |
| I-04 | 文字面试室 | P0 | 后端 SSE `message/state/done/error`，评估 JSON → 决策 → 流式发言；前端面试室 + SSE 消费已接入 | 🟡 前后端初版 |
| I-05 | 追问与节奏控制 | P0 | 每题最多 3 次，模型 `suggestedAction` 决定追问/换题；Java 管上限/方向池；无时间预算 | 🟡 后端初版 |
| I-06 | 提示 / 跳过 / 提前结束 | P0 | hint 每题一次、skip、finish、`CONDUCT_END` 后端已实现；前端按钮/确认已接入 | 🟡 前后端初版 |
| I-07 | 会话恢复 | P1 | 后端从 Redis 活动态恢复进度/轮次/用时；前端刷新从详情接口恢复 | 🟡 前后端初版 |
| I-08 | 简历快照 | P0 | 创建会话时冻结 READY confirmed 内容，后续修改不影响；归档写 resume_snapshot_json | ✅ 后端 |
| I-09 | 模拟面试前端页面与面试室 | P0 | 配置表单、计划预览、SSE 消费、已用时、刷新恢复、结束态；`pnpm build` 通过，待浏览器手动验证 | 🟡 前端初版 |
| I-10 | 模拟面试真实验证 | P0 | MySQL V5 + Redis 活动态 + 真实模型计划/评估/发言 + SSE + 断线恢复 | ⬜ |
| I-11 | 面试结束后的报告生成占位 | P1 | 报告分析未开发：结束页展示“正在生成面试分析报告…”加载动画 + 进度条，保留对话回顾；待报告模块接入后替换为真实报告 | ✅ 已替换为真实报告状态 |
| I-12 | 回答乐观上屏与单条重试 | P0 | 前端：发送后立即显示“我的回答”；评估失败保留气泡并在该条右下角重试（同一 `clientMessageId`）；后端回答在评估前已落库，无需改动 | ✅ 前端 |
| I-13 | 面试室单栏对话布局 | P1 | 前端：对话记录与输入框合并为一个 DeepSeek 式对话面板（上方消息流 + 下方固定输入区），高度随视口自适应 | ✅ 前端 |
| I-14 | 删除面试记录 | P0 | 前端：面试记录列表每条 + 面试详情页（进行中/已结束）都有「删除」入口，二次确认后调用 `DELETE /api/v1/interviews/{id}`（204），成功从列表移除；与报告状态无关（报告模块未实现，接口不校验报告） | ✅ 前端 |

## 5. 报告分析

> 开发计划（已确认）：[report-development-plan.md](report-development-plan.md)

| # | 事项 | 优先级 | 说明 | 状态 |
|---|---|---|---|---|
| P-01 | 逐轮评估与证据校验 | P0 | 证据必须引用真实轮次原文；无有效证据不写评分 | ✅ 后端（逐题分析 + 服务端校验） |
| P-02 | 异步报告生成 | P0 | `report_job` 任务表 + 重试 + 失败状态 | ✅ 后端（持久任务 + 步骤拆分 + 补偿扫描） |
| P-03 | 报告页与历史列表 | P0 | 展示整体摘要、技术维度、逐题分析、改进项 | ✅ 前后端（文字描述版） |
| P-04 | 报告生成失败重试 | P1 | `POST /reports/{sessionId}/retry` | ✅ 后端 + 前端按钮 |
| P-05 | 报告导出 PDF | P1 | 复用现有 `ReportContent` 结构，用 PDFBox 3.0.4 生成；初版先用文字描述，最终版出 PDF | ⬜ 待做 |
| P-06 | 报告质量校准 | P1 | 用虚构样本校准 Prompt 与阈值；真实模型效果未验证 | ⬜ 待做 |
| P-07 | 报告聚合路径（评估即证据） | P0 | `EvaluationAggregator` 聚合 v2 评估 + `report.question-batch.v1` 批量表达 1 次 + 汇总 1 次；v1 评估回退旧逐题路径；截断修复 + 输出预算 | ✅ 编译通过，待手动验证 |

## 6. 专业知识（知识树）

> 执行计划：[report-knowledge-execution-plan.md](report-knowledge-execution-plan.md)（1.2/1.3 及后续联动）

| # | 事项 | 优先级 | 说明 | 状态 |
|---|---|---|---|---|
| K-01 | 知识树表 + 内置 Java 后端种子 | P0 | V8 `skill_tree`/`knowledge_node`；12 模块 100 知识点（含 corePoints），三处 schema 同步 | ✅ |
| K-02 | 知识树只读接口 + 专业知识页 | P0 | `GET /skill-trees`、`GET /skill-trees/{id}`；导航「专业知识」+ 模块/知识点浏览页 | ✅ 编译与 typecheck 通过，待手动验证 |
| K-03 | 种子补常见考法 | P1 | 每个知识点补 commonQuestions，供计划生成候选池使用 | ⬜ |
| K-04 | 树的 AI 生成/编辑/确认 | P0 | 描述岗位异步生成（GENERATING→DRAFT→ACTIVE），走个人模型路由 | ⬜ |
| K-05 | 面试计划绑定知识节点 | P0 | 选树 + 候选池 + knowledgePointCode 校验落 knowledge_node_id（执行计划 2.5）；V9 迁移 + plan.v2 + 前端选树 | ✅ 编译与 typecheck 通过，待手动验证 |
| K-08 | 评估 v2 逐点命中 | P0 | interview.eval.v2 rubricHits（point/hit/quote），服务端白名单+引文校验写 hit/missed 两列；Mock 同步 | ✅ 编译通过，待手动验证 |
| K-06 | 掌握度与证据后端 | P0 | V10 `report_knowledge_assessment`/`user_knowledge_mastery`；报告成功事件 → 单场证据 → 掌握度重算（单场≤初步掌握、≥2 场才已掌握、FAIL 降一级）；删除面试级联重算；`GET /review/overview`、`GET /review/nodes/{id}`；报告详情 knowledge 区块 | ✅ 编译通过，待手动验证 |
| K-09 | 复习页前端 + 报告知识区块 | P0 | 执行计划 4.2：知识复习页（覆盖度+风险）、报告详情「知识掌握情况」区块 | ✅ typecheck 通过，待手动验证 |
| K-07 | 知识树手动验收 | P0 | 重启后端执行 V8，专业知识页确认 12 模块 100 知识点与核心要点 | ⬜ |

## 7. 工程化

| # | 事项 | 优先级 | 说明 | 状态 |
|---|---|---|---|---|
| E-01 | `git init` 与首次提交 | P0 | 已提交并推送到 GitHub（`zimucode/deep-interview`） | ✅ |
| E-02 | 文档图示同步 | P1 | `docs/diagrams/` 仍是旧 GitHub OAuth 版本，需更新为邮箱登录 + Redis Session；六层架构总览图已就绪 | ⬜ |
| E-03 | GitHub Actions CI | P1 | 后端 `mvn test` + 前端 lint/typecheck/build，push/PR 触发；已上线并绿色 | ✅ |
| E-04 | Dockerfile 与部署文档 | P1 | 后端镜像、前端构建、Compose 全栈、Nginx 反代 + HTTPS | ⬜ |
| E-05 | README 演示材料 | P1 | 截图与架构图已嵌入 README；演示视频待补 | 🟡 部分完成 |
| E-06 | Redis 版本升级 | P2 | 本机 3.2.100 已停止维护，Linux 部署建议 7.x/8.x 并开启密码 | ⬜ |
| E-07 | MySQL 8.4 正式验证 | P2 | 目前只在临时 MySQL 8.0.29 上验证过迁移与业务流程；V8–V10 尚未在真实 MySQL 执行 | ⬜ |
| E-08 | 移除测试用 H2 依赖 | P2 | 自动化测试仍用 H2 内存库，测试覆盖依赖真实 MySQL 特性后需替换 | ⬜ |
| E-09 | 核心模块补测试 | P0 | review/skilltree 0 测试；interview、report 测试覆盖偏低；补状态机流转、报告聚合、掌握度重算与删除级联用例 | ⬜ |
| E-10 | 拆分臃肿类与大型视图 | P1 | `InterviewService` 1105 行按状态机/评估校验/SSE/落库拆分；`InterviewDetailView`、`ProfileView` 拆子组件 | ⬜ |
| E-11 | 并发锁与部署形态说明 | P1 | 当前 `synchronized` 为 JVM 内锁，多实例需改 Redis 分布式锁；单实例部署需在文档明确限制 | ⬜ |
