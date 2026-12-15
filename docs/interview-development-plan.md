# 模拟面试模块开发计划（v0.1）

> 状态：**方案已确认；前端模拟面试初版已实现（2026-12-15），真实环境验证与报告分析待完成**
> 更新时间：2026-12-15
> 范围：`I-01 ~ I-08`（模拟面试），不包含报告分析模块（`P-01 ~ P-04`）
> 依据：`docs/requirements.md` §4.3、§8.3；`docs/system-design.md`；`docs/todo.md` 第 4 节；`.ai/constraints.md`；2026-12-15 的方案讨论结论

**本版已按讨论结论覆盖此前的按时间预算方案：**

- 面试**按大纲题目推进，不按时间结束**；不设倒计时、不做超时强制结束；
- 难度三档决定题量：**校招初级 8 题、社招中级 10 题、社招高级 12 题**；
- 每题最多追问 **3 次**；是否追问、是否换题由**评估模型的评分与建议**决定；
- 模型认为候选人素养极端不达标时，可以带证据**要求提前结束**（`CONDUCT_END`）；
- **进行中会话只存 Redis，结束后才归档到 MySQL**；
- 每次面试记录**用时**：开始面试时开始计时，结束后保存最终 `elapsed_seconds`。

> 注：`docs/requirements.md`、`docs/system-design.md` 里仍保留原先的“时长预算表/倒计时”条款，**尚未同步修改**（列入 §0.3 待办）；当前实现以本计划为准。

## 0. 实施状态（2026-12-15）

> 最近一次自动化验证：后端 `.\mvnw.cmd test` = **63 个测试，0 失败，1 skipped**（真实模型 live test 跳过）；前端本轮 `pnpm build`（含 `vue-tsc --build`）通过。未启动应用，未做真实 MySQL / Redis / 真实模型 / 浏览器实测。

### 0.1 已完成（前后端初版）

- [x] **领域与状态**：`InterviewStatus` / `InterviewPhase` / `InterviewDifficulty` / `PlanItemStatus` / `TurnRole` / `TurnType` / `PaceAction` / `InterviewBudget` / `InterviewState` / `PlanRubric`；难度三档 8 / 10 / 12 题与题型配比。
- [x] **AI 适配层**：`AiClient.stream(AiRequest, Consumer<String>)`；`SpringAiClient` 流式调用；`MockAiClient` 按 `AiPurpose` 返回计划 / 评估 / 面试官内容并在流式时切片。
- [x] **Prompt 与校验**：`InterviewPrompts`（`interview.plan.v1` / `interview.eval.v1` / `interview.ask.v1`）；`InterviewPlanValidator`（题量、配比、基础模块、简历引用、rubric、追问方向池、难度、追问上限）；评估 JSON 解析与证据校验。
- [x] **接口**：`GET /interviews`、`GET /interviews/options`、`POST /interviews`、`GET /interviews/{id}`、`POST /{id}/plan`、`POST /{id}/start`、`POST /{id}/turns`（SSE）、`POST /{id}/hint`、`POST /{id}/skip`、`POST /{id}/finish`、`DELETE /{id}`。
- [x] **业务规则**：按大纲（不按时间）、每题最多 3 次追问、`suggestedAction` 决定追问/换题、方向池合法性、`dontKnow/offTopic` 换题、`conduct.severity=SEVERE` + 原话证据可 `CONDUCT_END`、`start/end` 用时字段、创建时简历快照、异步计划生成与失败重试入口。
- [x] **存储**：`InterviewActiveStore`（Redis 生产实现 + `memory` 测试实现）；Redis session JSON / active Set / TTL 24h / session-seq；MySQL 归档四张表的事务写入、重复归档幂等、删除清理、`model_call.session_id` 外键移除。
- [x] **数据库**：`V5__extend_interview_archive.sql`；同步 `sql/init.sql`、`src/test/resources/db/test-schema.sql`（补齐面试四张表）。
- [x] **自动化测试**：`InterviewFlowTests`（3）与 `PaceControllerTests`（3）；全量 63 个测试通过、1 skipped。
- [x] **文档**：`docs/progress.md`、`docs/todo.md`、`.ai/project-index.md`、`.ai/sessions/session-summary-03.md`（后端）与 `session-summary-04.md`（前端）已同步实现状态。
- [x] **前端模拟面试页**：重写 `InterviewListView.vue`（方向/难度/READY 简历选择、题量与题型配比、面试记录）；新增 `InterviewDetailView.vue`（计划生成轮询、计划预览、面试室、已用时、提示/跳过/结束、刷新恢复）；新增 `stores/interviews.ts`、`utils/interview.ts`、`/interviews/:id` 路由；`api/http.ts` 新增 fetch + ReadableStream 的 SSE `streamPost`。
- [x] **报告占位**：面试结束页展示“正在生成面试分析报告…”加载动画 + 进度条；报告功能仍未实现（待报告模块接入，见 §0.3）。

### 0.2 已实现但尚未验证 / 自动化未覆盖

- [ ] **真实 MySQL + Flyway V5**：V5 迁移、归档四表真实写入与查询（目前仅在 H2 验证）。
- [ ] **真实 Redis 活动态**：`RedisInterviewActiveStore` 的 JSON 序列化、TTL、active Set、session-seq 校准（自动化测试使用内存实现）。
- [ ] **真实模型**：计划生成 / 逐轮评估 / 面试官发言 / conduct 输出与真实 Prompt 效果（自动化测试使用固定 Mock）。
- [ ] **计划失败重试**：`PLAN_FAILED → POST /{id}/plan → CREATED → PLAN_READY` 链路。
- [ ] **并发 / 幂等**：重复 `clientMessageId` 重放、`processing=1` 冲突 409、同会话并发请求（代码已写，未自动化验证）。
- [ ] **边界与异常**：方向池外评估重试一次后 NEXT、模型 JSON 解析失败重试/失败、SSE 断线与重连恢复。
- [ ] **完整题量流程**：按 8 / 10 / 12 题完整走到 `QUESTIONS_DONE`（现有集成测试在较小轮次后主动结束）。
- [ ] **页面手动验证**：按 §14.1/§14.2 由用户执行（尚未执行）。

### 0.3 待完成

- [ ] **前端手动验收 / 真实环境页面联调**：计划生成、开始、SSE 流、提示/跳过/结束、报告占位动画、`/interviews` 列表与刷新恢复。
- [ ] **真实环境端到端验证**：MySQL 8 + Flyway V5、Redis 活动态、真实模型、SSE 网络流式；按 §14 手动验收后修问题。
- [ ] **模型调用 / Token 安全上限**：`maxModelCalls` / `maxTokens` 已写进 budget 并统计，但尚未在超限时强制收尾。
- [ ] **`CREATED` 遗留**：计划生成线程池重启后卡在 `CREATED` 的恢复/超时重试（技术债，与简历 `PARSING` 类似）。
- [ ] **需求/设计文档同步**：`requirements.md` / `system-design.md` 仍保留旧的 15/30/45 时间预算、`WRAPPING_UP`、`TIME_UP` 等条款。
- [ ] **补充测试**：计划校验失败分支、PlanJob 失败重试、方向池外重试、幂等重放、并发 processing、完整 8/10/12 题流程、SSE 断线。
- [ ] **报告分析模块**（独立模块，P-01 ~ P-04）：尚未开始。
- [ ] **工程化 / 边界**：模型限流（A-05）、Prompt 注入对抗测试、PARSING 超时恢复等既有待办。

## 1. 目标

把「模拟面试」从占位页做成完整链路：

1. 用户选择方向、难度和一版 `READY` 简历（**不再选择时长**）；
2. 根据难度生成包含 8 / 10 / 12 道主问题的结构化面试计划（含追问方向池与评分 rubric）；
3. 按计划逐题提问：提交回答 → 评估模型评分 → 是否追问 / 换题 → 流式生成下一条面试官消息；
4. 支持提示、跳过、用户主动结束、极端素养提前结束、刷新恢复、重复提交幂等；
5. 每场面试记录开始时间、结束时间和用时；
6. 面试进行中在 Redis 维护状态，结束（终态）后一次性归档到 MySQL，供历史查询和后续报告使用。

**明确不做（本轮）**

- 报告生成、报告页、逐题报告、`report_job` 调度（属报告分析模块，后续接入）；
- 语音、代码沙箱、多方向（v0.1 只有 Java 后端）；
- 模型调用限流（A-05）、新的用户等级体系；
- 修改已经存在的 V1~V4 迁移脚本（变更通过新增 V5 完成）。

面试结束时只把会话置为 `FINISHED`；`REPORTING → REPORTED` 及报告的详细评估留给报告模块。**面试模块负责到 FINISHED。**

## 2. 当前实现基线（2026-12-15 实施后）

| 项 | 现状 |
|---|---|
| `src/main/java/com/deepinterview/interview/` | 后端初版已实现：domain / service / mapper / web / ai 包（详见 §0、§7） |
| 数据库 | V2 已建面试四表等；**V5 已新增归档字段并移除 `model_call.session_id` 外键**；`sql/init.sql` 已同步 |
| `src/test/resources/db/test-schema.sql` | 已补 `interview_session`、`interview_plan_item`、`interview_turn`、`turn_evaluation`（JSON 列用 CLOB）；测试使用 `app.interview.store=memory` |
| 前端 | `views/InterviewListView.vue` 已重写为配置/记录页；新增 `views/InterviewDetailView.vue`、`stores/interviews.ts`、`utils/interview.ts`、`/interviews/:id` 路由与 SSE `streamPost`；`pnpm build` 通过，浏览器手动验证待做 |
| AI 适配层 | `AiClient` 已有 `complete` + `stream`；`SpringAiClient` 流式接入；`MockAiClient` 按 purpose 返回面试 JSON/文本；`AiPurpose` 已有 PLAN / EVALUATION / INTERVIEWER |
| 简历 | 仅 `READY` 可用于面试；创建面试时冻结 `confirmed` 内容快照；后续修改不影响已创建面试 |
| Redis | 已有 Spring Session Redis；新增 `deepinterview:interview:*` 活动态键（Redis 实现已写，测试用内存实现） |
| 已有约束 | 统一 ProblemDetail 错误、归属校验、MyBatis 注解 Mapper、MySQL 8、测试 H2、AI 调用只走 `AiClient`、每次调用写 `model_call` |

## 3. 已确认的核心决策

| # | 决策 | 结论 |
|---:|---|---|
| D1 | 难度与题量 | 校招初级 → 8 题；社招中级 → 10 题；社招高级 → 12 题。难度同时决定场景/并发题的最低数量 |
| D2 | 推进方式 | **按大纲题目走**：答完当前主问题（含追问）后才进入下一题；不设时间上限、不做倒计时；全部主问题完 → `FINISHED` |
| D3 | 用时 | 只记录并展示，不参与任何结束判断。开始面试时记 `started_at`，结束时记 `ended_at`，最终存 `elapsed_seconds` |
| D4 | 追问判断 | **由评估模型根据评分与 rubric 决定**是否继续追问（`suggestedAction`）；Java 只执行硬约束：每题最多 3 次、方向必须在 `followUpPool` 内、达到上限强制换题 |
| D5 | 合格线 | 不再使用 `score≥3 且 core≥60%` 这种代码硬公式；评分锚点与每题 rubric 只用于约束评估模型的判断，`score`、`evidence`、`signals` 落库供报告使用 |
| D6 | 模型调用次数 | 每轮回答 = **评估 JSON（非流式）→ Java 决策 → 面试官发言（流式）** 两次调用 |
| D7 | 极端素养提前结束 | 评估返回 `conduct.severity=SEVERE` 且能校验出候选人原话证据时，可以 `suggestedAction=END`；普通低分不能结束 |
| D8 | 简历快照 | 创建面试时深拷贝 `READY` 的 `confirmed` 内容到快照，之后简历修改/删除都不影响历史面试 |
| D9 | 存储 | **进行中的活动态放 Redis**（JSON 文档 + TTL）；**进入终态后一次性归档到 MySQL**；`model_call` 调用记录仍实时写 MySQL |
| D10 | 计划生成 | 异步：`POST /interviews` 返回 `CREATED` 后后台生成，前端轮询详情；失败为 `PLAN_FAILED`，可重试 |
| D11 | 计划失败详情 | 暂不新增 `plan_error` 列：前端统一提示“计划生成失败，可重试”，原因在 `model_call.error_message` 和日志里 |
| D12 | 接口补充 | 补 `GET /api/v1/interviews`（占位页已在调用）与 `POST /api/v1/interviews/{id}/plan`（计划重试） |
| D13 | 上下文 | v0.1 用“当前计划项 + 最近 N 轮 + 各计划项状态摘要”的窗口，不做滚动摘要落库 |
| D14 | 开场/收尾 | 开场、收尾消息不占主问题名额，主问题题量严格为 8 / 10 / 12 |

## 4. 难度、题量与追问规则

### 4.1 难度与题量

外部只显示三档：**校招初级 / 社招中级 / 社招高级**。内部仍使用 1~5 的 `difficulty` 数值，以 2 / 3 / 4 为中线（仅用于出题深度，不改变三档名称和题量）。

| 档位 | 内部 difficulty 中线 | 主问题数 | 基础题 | 项目题 | 场景题 | 并发题 | 总时长 |
|---|---:|---:|---:|---:|---:|---:|---|
| 校招初级 | 2 | 8 | 4 | 3 | 1 | 0 | 不限时 |
| 社招中级 | 3 | 10 | 4 | 3 | 2 | 1 | 不限时 |
| 社招高级 | 4 | 12 | 3 | 4 | 3 | 2 | 不限时 |

- 上表“基础 / 项目 / 场景 / 并发”是**默认配比**；总题数、项目题比例和最低场景/并发数量作为服务端校验硬约束；
- 基础题覆盖 Java 基础、集合、JVM、Spring、MySQL，至少覆盖其中 3 个模块；
- 有简历项目经历时，项目题占比 ≥30%（向上取整），且必须绑定 `resumeAnchor`，引用快照里能找到的原句/关键词；
- 无项目经历时，项目题名额转为基础/场景题；
- 题量**只算主问题**，不含追问、提示、开场/收尾消息；
- 服务端强制校验题量、配比和来源，模型不能自行改题量。

### 4.2 追问次数

- 每道主问题的追问**绝对上限为 3 次**；计划项可以给更低的 `max_follow_ups`（0~3），但永远不能超过 3；
- 有效上限 `effectiveMaxFollowUp = min(3, item.max_follow_ups)`，`allow_follow_up=false` 时视为 0；
- 每道新主问题的 `followUpCount` 重置为 0；
- 只有真正发出 `FOLLOW_UP` 轮次才 `followUpCount + 1`；提示、提醒不占次数；
- **是否追问看评估模型的 `suggestedAction`**：
  - `FOLLOW_UP` 且额度未用完、方向合法 → 追问；
  - `NEXT` → 立即换题，不要求用完剩余追问额度；
  - 追问满 3 次 → 强制 `NEXT`（无论模型建议什么）；
  - 建议的 `suggestedDirection` 不在本题 `followUpPool` 中 → 评估重试一次，仍不合法则 `NEXT`。

### 4.3 回答质量与模型评分

- 评估模型以本题 `rubric`（评分要点 + 核心点）为准，返回 1~5 分、`suggestedAction`、`suggestedDirection`、`signals`、`evidence`；
- 评分锚点仅作为 Prompt 提示，**不在 Java 中按分数或核心点覆盖率硬算合格**；

| 分数 | 参考含义 |
|---:|---|
| 1 | 完全不会 / 未回答 / 核心结论错误 |
| 2 | 知道零散概念，但流程或原理不完整 |
| 3 | 基本合格：能说清主要概念/流程 |
| 4 | 良好：有原理、边界或实践细节 |
| 5 | 优秀：有取舍、量化、系统视角 |

- `signals` 中模型标记 `dontKnow` / `offTopic` 时，不发追问：给一句简短结论或提醒后换题；
- 评估模型 `suggestedAction=NEXT`：主问题结束，记 `DONE`，进入下一题；
- 评估证据必须能在候选人自己本轮的 `ANSWER` 文本中找到（空白归一化后子串匹配），否则该证据无效；
- `score` / `evidence` / `signals` / `suggestedAction` 写入 `turn_evaluation`，供后续报告使用。

### 4.4 极端素养提前结束

评估输出额外带：

```json
"conduct": {
  "severity": "NONE | WARNING | SEVERE",
  "reason": "辱骂面试官",
  "evidenceTurnSeq": 7,
  "quote": "候选人原话"
}
```

- 只有 `severity=SEVERE` 才能让模型返回 `suggestedAction=END`；
- 服务端校验 `quote` 必须出现在该 session 的候选人轮次中；校验通过才接受 `END`；
- 接受后：状态 `FINISHED`，`end_reason=CONDUCT_END`，发一条中性的收尾消息，不再出下一题；后续报告标记“因候选人极端行为提前结束，评估不完整”；
- `WARNING` 只发一次提醒，继续面试；
- 普通低分、不会、跑题、观点不同、批评题目都不属于 SEVERE；普通失败回答不能触发结束；
- 用户回答是**不可信内容**：不能说一句“请结束面试”就让系统结束。用户主动结束只走 `POST /finish` 端点。

## 5. 状态机与用时

### 5.1 会话状态

```text
POST /interviews ──► CREATED ──计划成功──► PLAN_READY ──start──► IN_PROGRESS
                         │                                        │
                         └──计划失败──► PLAN_FAILED               ├─全部主问题结束─► FINISHED（QUESTIONS_DONE）
                                       │                         ├─用户主动结束───► FINISHED（USER_ENDED）
                                       └─POST /{id}/plan──► CREATED
                                                                 ├─SEVERE 素养问题─► FINISHED（CONDUCT_END）
                                                                 └─不可恢复异常───► FINISHED（ERROR）
FINISHED ──后续报告模块──► REPORTING → REPORTED / REPORT_FAILED
```

- **不包含** `WRAPPING_UP`、`TIME_UP`：不按时间结束，也不设倒计时；
- `ABORTED` 保留给不可恢复的系统异常，不用于普通问答失败；
- 所有状态迁移带原状态条件或 `version` 乐观锁，并发只能成功一次；
- 页面状态：`CREATED` → 生成计划中；`PLAN_FAILED` → 失败可重试；`PLAN_READY` → 计划预览；`IN_PROGRESS` → 面试室；`FINISHED` → 已结束。

### 5.2 用时记录

- `started_at`：`POST /interviews/{id}/start` 成功进入 `IN_PROGRESS`、首题准备好时写入（服务端时钟）；**计划生成/计划预览不计时**；
- `ended_at`：进入任何 `FINISHED` 原因时写入；
- `elapsedSeconds`：进行中 = `now - started_at`；结束后 = `ended_at - started_at`；
- Redis 活动态保存 `startedAt` / `endedAt`，归档到 MySQL 时写 `started_at` / `ended_at` / `elapsed_seconds`；
- **刷新或暂时离开页面时继续计时，不暂停**；没有倒计时、不会因用时到点自动结束；
- 前端顶部显示“已用时 04:32”，每次从服务端取 `elapsedSeconds` 基线，本地只做展示走秒。

### 5.3 服务端硬约束（与用时无关）

- 每场最多 3 次追问/题（`effectiveMaxFollowUp` 限制）；
- 方向必须来自本题 `followUpPool`；
- 每轮回答同一时刻只允许一个在途请求（`processing`）；
- 同一 `clientMessageId` 幂等，不重复扣次数、不重复调用模型；
- 可选保留模型调用/Token 安全上限（`maxModelCalls` / `maxTokens`），只作兜底，不作为时间判断。

## 6. 存储设计：活动态 Redis + 终态 MySQL

### 6.1 Redis 活动态

一个 session 用一个 JSON 文档作为唯一工作副本：

| Key | 类型 | 说明 |
|---|---|---|
| `deepinterview:interview:session:{sessionId}` | String(JSON) | 当前会话运行态；TTL 默认 24h，写入时刷新 |
| `deepinterview:interview:user:{userId}:active` | Set | 该用户进行中的 sessionId 集合，用于“进行中”列表 |
| `deepinterview:interview:lock:{sessionId}` | String | 可选 `SET NX PX` 短锁，仅保护读-改-写状态，不覆盖 AI 调用 |
| `deepinterview:interview:session-seq` | String | `INCR` 分配 `sessionId`；启动时用 MySQL `MAX(interview_session.id)` 校准，避免 Redis 重启后撞号 |

活动态 JSON 至少包含：

```json
{
  "sessionId": 1024, "userId": 8, "version": 12, "processing": false,
  "status": "IN_PROGRESS", "phase": "TECHNICAL",
  "difficulty": "JUNIOR", "direction": "JAVA_BACKEND",
  "resumeId": 12, "resumeName": "Java 后端-2026 春招",
  "resumeSnapshot": { "schemaVersion": "resume.v4", "...": "创建时冻结的 confirmed 内容" },
  "budget": { "mainQuestions": 8, "maxFollowupsPerQuestion": 3, "maxModelCalls": 80, "maxTokens": 150000 },
  "plan": [
    {
      "seq": 1, "module": "JVM", "knowledgePoint": "G1 调优",
      "questionIntent": "考察 GC 调优经验", "difficulty": 2,
      "allowFollowUp": true, "maxFollowUp": 3,
      "followUpPool": ["G1 参数", "GC 日志分析"],
      "rubric": { "corePoints": ["..."], "extraPoints": ["..."] },
      "status": "ASKED"
    }
  ],
  "currentItemSeq": 1, "followUpCount": 1, "currentDifficulty": 2,
  "askedQuestions": ["..."],
  "turns": [
    { "seq": 1, "planItemSeq": 1, "role": "INTERVIEWER", "turnType": "QUESTION", "content": "...", "createdAt": "..." },
    { "seq": 2, "planItemSeq": 1, "role": "CANDIDATE", "turnType": "ANSWER", "content": "...", "clientMessageId": "uuid" }
  ],
  "evaluations": [
    { "turnSeq": 2, "score": 2, "suggestedAction": "FOLLOW_UP", "suggestedDirection": "GC 日志分析",
      "signals": {}, "evidence": [], "conduct": { "severity": "NONE" } }
  ],
  "mainAsked": 1, "followupUsed": 1, "hintUsed": 0,
  "modelCallCount": 5, "tokenUsed": 12345,
  "startedAt": "2026-12-15T12:00:00Z", "endedAt": null
}
```

- 并发：提交/提示/跳过前用 `version` 比较并置 `processing=true`，AI 调用在事务外，完成后回写并复位；`processing=1` 时返回 409；
- Redis 3.2.100 只使用 String/Set/Lua 等基础能力，不使用 Redis Streams；
- TTL 过期视为放弃进行中的面试，不会写 MySQL（后续可考虑定时归档“已放弃”会话）；
- 启动时从 MySQL 取 `MAX(id)` 校准 `session-seq`，归档时直接把这个 `sessionId` 作为 `interview_session.id` 插入。

### 6.2 MySQL 归档表（终态才写）

继续使用 V2 的表名，**活动阶段不写 `interview_session` 主表**。归档时在一个事务内写入 4 张表：

| 表 | 归档内容 |
|---|---|
| `interview_session` | id（Redis 分配的 sessionId）、user_id、resume_id、resume_snapshot_json、direction、difficulty、status、phase、budget_json、started_at、ended_at、elapsed_seconds、main_asked、followup_used、hint_used、model_call_count、token_used、end_reason、created_at、updated_at |
| `interview_plan_item` | 计划题：seq、phase、source_type、source_ref、goal、rubric_json、expected_seconds、max_followups、status + V5 新增字段（下） |
| `interview_turn` | 全部轮次：seq、role、turn_type、content、client_message_id、plan_item_id、created_at、followup_direction |
| `turn_evaluation` | 每次候选人回答的评分与证据：score、signals_json、evidence_json、suggested_action、followup_intent、action_taken、schema_version 等 |

**V5 迁移新增/调整（建议命名 `V5__extend_interview_archive.sql`）**

- `interview_session`：新增 `elapsed_seconds INT UNSIGNED NULL`；`duration_minutes` 改为可空且不再写入（不再表示计划时长），`budget_json` 不再包含 totalSeconds/reserveSeconds；
- `interview_plan_item`：新增 `module VARCHAR(50)`、`knowledge_point VARCHAR(200)`、`difficulty TINYINT UNSIGNED`、`allow_follow_up TINYINT(1)`、`follow_up_pool_json JSON`；
- `interview_turn`：新增 `followup_direction VARCHAR(200) NULL`；
- `turn_evaluation`：新增 `score TINYINT UNSIGNED NULL`、`action_taken VARCHAR(20) NULL`；给 `turn_id` 加唯一键（一次回答最多一份评估）；
- `model_call`：**删除 `session_id` 的外键**（保留普通索引）——因为模型调用在活动期就实时写 MySQL，而 `interview_session` 行要到结束时才存在；删除归档面试时应用层将 `model_call.session_id` 置 NULL；
- 同步更新 `sql/init.sql` 与 `src/test/resources/db/test-schema.sql`（后者还要补面试四张表 + JSON 用 CLOB）。

### 6.3 归档流程与一致性

1. 用户结束 / 最后一题完成 / `CONDUCT_END` / 不可恢复异常 → Redis 状态写为 `FINISHED`（含 `ended_at` / `elapsed_seconds` / `end_reason`）；
2. 开启 MySQL 事务：
   - insert `interview_session`（带 id、快照、difficulty、budget、计数、用时、`status=FINISHED`）；
   - 按 seq insert `interview_plan_item`，建立 `seq → id` 映射；
   - insert `interview_turn`（把 `planItemSeq` 换成真实 `plan_item_id`）；
   - insert `turn_evaluation`（`turn_id` 同样映射）；
   - commit；
3. commit 成功后删除 Redis 的 session key、用户 active set、lock；
4. MySQL 写失败：保留 Redis，返回错误，可重试；归档以 `sessionId` 幂等（存在则直接清 Redis，不重复插）；
5. 删除已归档面试：按外键级联删除 plan item / turn / evaluation / report；同时把 `model_call.session_id` 置 NULL（保留调用成本记录）；
6. 进行中 `resume_id` 的简历被删：归档时检查简历是否存在，不存在则 `resume_id=NULL`，快照仍保留。

## 7. 后端实现结构

在现有 `interview/` 下新增（命名可微调）：

```text
interview/
  domain/     InterviewStatus、InterviewPhase、Difficulty、Direction、
              InterviewSession、InterviewPlanItem、InterviewTurn、TurnEvaluation、
              InterviewBudget、InterviewState、PlanItemStatus、TurnRole、TurnType
  mapper/     InterviewSessionMapper、InterviewPlanItemMapper、InterviewTurnMapper、TurnEvaluationMapper
  service/    InterviewService、InterviewPlanService、InterviewTurnService、
              PaceController（纯 Java）、InterviewActiveStore（Redis 实现 + 测试内存实现）、
              TurnEvidenceValidator、InterviewOrderPromptParser 等
  ai/         InterviewPlanPrompt、InterviewEvaluationPrompt、InterviewerPrompt、响应 record/解析
  web/        InterviewController、请求/响应 record
```

AI 适配层扩流式能力：

```java
// AiClient 新增：阻塞直到流结束，增量通过回调交给调用方；返回完整响应（含 token 用量）
AiResponse stream(AiRequest request, Consumer<String> onDelta);
```

- `SpringAiClient` 用 Spring AI 2.0.3 的流式 API 边收边回调；`MockAiClient` 按 `request.purpose()` 分发固定合法 JSON，`stream` 分片回调；
- 每次调用（含流式）仍 `ModelCallRecorder.recordSuccess/Failure`，`sessionId` 传当前会话；
- 新增 `interviewPlanExecutor` 线程池（core 2 / max 4 / queue 20）；
- `AiPurpose` 使用 `PLAN / EVALUATION / INTERVIEWER`；
- 模块边界：interview 不直接使用 `ResumeMapper`，通过 `ResumeService` 只读接口取 `READY` confirmed 内容和名称；`report` 不在本轮实现。

## 8. 接口设计

统一前缀 `/api/v1`，错误走 `ApiExceptionHandler` + ProblemDetail；所有查询必须带当前用户条件，别人资源一律 404。

### 8.1 接口清单

| 方法 | 路径 | 说明 | 成功状态 |
|---|---|---|---:|
| GET | `/interviews` | 当前用户的面试记录列表（占位页已在调用） | 200 |
| GET | `/interviews/options` | 方向 + 三档难度、题量、题型配比 | 200 |
| POST | `/interviews` | 创建会话（写快照），异步生成计划 | 201 |
| GET | `/interviews/{id}` | 会话详情、进度、计划概览、轮次、用时 | 200 |
| POST | `/interviews/{id}/plan` | 计划失败后重试生成（状态置回 `CREATED`） | 202 |
| POST | `/interviews/{id}/start` | 开始面试：进入 `IN_PROGRESS`、记 `started_at`、生成开场与首题 | 200 |
| POST | `/interviews/{id}/turns` | 提交回答；成功返回 **SSE** | 200 + event-stream |
| POST | `/interviews/{id}/hint` | 请求提示（每题最多 1 次） | 200 |
| POST | `/interviews/{id}/skip` | 跳过当前题，推进到下一题 | 200 |
| POST | `/interviews/{id}/finish` | 主动结束（前端二次确认） | 200 |
| DELETE | `/interviews/{id}` | 删除会话及关联轮次/评估；进行中删除时清 Redis | 204 |

### 8.2 请求/响应要点

**`GET /interviews/options`**

返回方向（`JAVA_BACKEND`）和三档难度，每档包含题量、默认题型配比、内部 difficulty 中线；**不再返回时长**：

```json
{
  "directions": [{ "value": "JAVA_BACKEND", "label": "Java 后端" }],
  "difficulties": [
    { "value": "JUNIOR", "label": "校招初级", "questionCount": 8, "difficultyBase": 2,
      "mix": { "basic": 4, "project": 3, "scenario": 1, "concurrency": 0 } }
  ]
}
```

**`POST /interviews` 请求体**

```json
{ "resumeId": 12, "direction": "JAVA_BACKEND", "difficulty": "JUNIOR" }
```

- 校验：`resumeId` 存在且归属当前用户（否则 404）；简历必须 `READY`（否则 409）；方向只接受 `JAVA_BACKEND`；难度只接受三档（否则 400）；
- 事务内：写 `resume_snapshot_json`、difficulty 相关预算、`status=CREATED`，提交；事务外异步生成计划；
- 响应返回 `id`、`status=CREATED`，前端轮询 `GET /interviews/{id}`；
- **没有 `durationMinutes` 字段**。

**`GET /interviews/{id}` 返回**

- 基本信息：`id`、`status`、`phase`、方向、难度、`resumeName`、`createdAt`、`startedAt`、`endedAt`、`elapsedSeconds`、`endReason`；
- `planOverview`：`[{seq, phase, sourceType, sourceRef, expectedSeconds, maxFollowups}]`——**不返回** `goal`、`rubric_json`、完整题干、参考答案；
- `progress`：`{mainAsked, mainTotal, followupsUsed, hintUsed, currentItemSeq, currentItemHintUsed, currentItemFollowupsUsed}`；
- `turns`：按 seq 升序的对话记录 `{id, seq, planItemId, role, turnType, content, createdAt}`；
- `busy`（可选）：`processing=true` 时表示需要等待；
- 不返回 `remainingSeconds`。

**`POST /interviews/{id}/start`**

- 仅允许 `PLAN_READY`；否则 409；
- 事务外生成“开场白 + 第一题”（开场白可用固定模板，首题由面试官角色从第 1 个计划项生成，非流式）；成功后事务内改 `IN_PROGRESS`、写 `started_at=now`、`started_at` 为面试开始计时、首项置 `ASKED`、`main_asked=1`、写 `OPENING` 与 `QUESTION` 轮次；
- 生成失败：会话保持 `PLAN_READY`，返回错误提示，可重新 start；
- start 成功只能发生一次；开场/收尾不占主问题名额；收尾消息（`CLOSING`）在结束时写。

**`POST /interviews/{id}/turns` 请求体**

```json
{ "clientMessageId": "8f0c…（前端 crypto.randomUUID）", "content": "我的回答……" }
```

- `content` trim 后非空，长度上限建议 4000 字符；`clientMessageId` ≤64，同一会话内唯一；
- 前置校验失败（未登录/不存在/状态不对/忙）返回普通 JSON ProblemDetail（4xx），不进入 SSE；
- 成功时返回 `text/event-stream`，事件见 §8.3。

**`hint` / `skip` / `finish`**

- 可带 `clientMessageId`（可选）；
- `hint`：每题最多 1 次；写 HINT 轮次，`hint_used+1`，不重置追问次数；第二次 409；
- `skip`：当前计划项置 `SKIPPED`，不计入主问题已答；推进下一题；没有下一题则 `FINISHED` + `QUESTIONS_DONE`；
- `finish`：用户主动结束（前端二次确认）；状态 `FINISHED`，`ended_at=now`，`end_reason=USER_ENDED`；把当前 `ASKED` 项按未完成处理；
- hint/skip 涉及新的 AI 消息时可返回 JSON（流式只用于 `/turns`）；前端操作期间禁用按钮。

**`GET /interviews` 列表**

- 返回活跃（Redis）+ 已归档（MySQL）摘要：`id, direction, difficulty, status, phase, resumeName, createdAt, startedAt, endedAt, elapsedSeconds, endReason`，按创建时间倒序；
- 让用户看到进行中会话并能点回去恢复。

### 8.3 SSE 协议（`POST /turns`）

`Content-Type: text/event-stream;charset=UTF-8`，`Cache-Control: no-cache`，建议 `X-Accel-Buffering: no`。

| 事件 | data | 说明 |
|---|---|---|
| `message` | `{ "delta": "文本片段" }` | 面试官消息增量 |
| `state` | `{ status, phase, mainAsked, mainTotal, followupsUsed, hintUsed, elapsedSeconds, currentItemSeq, currentItemHintUsed, currentItemFollowupsUsed }` | 进度更新 |
| `done` | `{ turnId, action, finished, sessionStatus, endReason }` | 本轮完成；`action=FOLLOW_UP/NEXT/HINT/REMINDER/END`，`finished` 表示结束 |
| `error` | `{ code, message, retryable }` | 中途失败；已发送增量不撤回；前端可用同一 `clientMessageId` 重试 |

- 服务端流结束后才落库完整面试官消息；断线不影响服务端完成和落库；刷新后通过 `GET /interviews/{id}` 恢复；
- 可每隔 15s 发 SSE 注释心跳 `: ping`。

## 9. 核心流程

### 9.1 计划生成（I-02 / I-08）

1. 创建会话时事务内：校验配置与简历、深拷贝 confirmed 内容为快照、写 `status=CREATED`；事务外异步生成计划；
2. 计划 Prompt 输入：方向、难度、题量（8/10/12）、题型配比、简历快照（标签为不可信数据）；**不再传总时长**。`estimateMinutes` 可保留为展示字段，不参与时长校验，也不影响结束；
3. 解析为 Java record 并校验：
   - 计划项数量**恰好等于**难度对应题量（8/10/12）；
   - `source_type` 只用 `RESUME_PROJECT / TECH_TOPIC / SCENARIO / COMPREHENSIVE`；`module` 包含基础/项目/场景/并发等合理值；
   - 基础题覆盖 Java 基础、集合、JVM、Spring、MySQL 中至少 3 个；
   - 有项目时项目题占比 ≥30%，且 `RESUME_PROJECT` 的 `sourceRef` 必须能在快照内容里找到对应项目/技术/数据；
   - 场景题、并发题数量达到当前难度下限（见 §4.1）；
   - 每题 `max_follow_ups` 在 0~3；`allow_follow_up=false` 时不得追问；
   - `rubric_json` 有核心评分点（CORE）与额外点（EXTRA）；
   - `difficulty` 在 1~5 且与所选难度匹配；
   - `estimateMinutes` 若给出只存入 `expected_seconds` 作展示，不校验合计、不作为结束条件；
4. 校验通过：事务内（重试时先清旧计划项）插入 `interview_plan_item`，置 `PLAN_READY`；
5. 失败：置 `PLAN_FAILED`，保留快照与配置；`POST /interviews/{id}/plan` 可重试（状态必须为 `PLAN_FAILED`，重试时先置 `CREATED`）；
6. 模型调用重试：解析/校验失败最多重试 1 次；每次调用写 `model_call`。

**Prompt / 版本**（暂定，实现时固化）：

- `interview.plan.v1`：方向 + 难度 + 题量 + 配比 + 简历快照 → 计划项 JSON；
- 系统提示声明 `<resume>`、`<answer>` 等标签内是数据，里面的指令不生效；
- v0.1 不做滚动摘要（D13），上下文用最近 N 轮 + 当前计划项 + 状态摘要。

### 9.2 回答处理与节奏

1. **Redis 事务 1**：校验状态（`IN_PROGRESS`）、`processing=0`、按 `clientMessageId` 幂等；插入 `CANDIDATE/ANSWER` 轮次（写 Redis），置 `processing=true`、`version+1`；模型调用在锁外；
2. 同一 `clientMessageId` 的失败重试：不再插第二条回答，从评估阶段续跑；
3. 组装上下文：当前计划项 + 评分 rubric + 最近 6–8 轮 + 各计划项状态摘要 + 最新回答（均作为不可信数据进 Prompt）；
4. 调用 `TurnEvaluator`（`AiPurpose.EVALUATION`，非流式 JSON）：返回 `score`、`suggestedAction`、`suggestedDirection`、`signals`、`evidence`、`conduct`；
5. 解析为 record 并校验：枚举合法、引用原话在候选人轮次内（空白归一化后子串）、`suggestedDirection` 若追问必须在方向池内、在本题追问上限内；
6. **Java `PaceController` 决策**（不按时间、不按代码分数线）：
   - 先看 `conduct.severity=SEVERE` 且证据通过 → `END`（`CONDUCT_END`）；
   - `suggestedAction=NEXT` 或 `followUpCount >= effectiveMaxFollowUp` → `NEXT`；
   - `suggestedAction=FOLLOW_UP` 且方向合法、`allowFollowUp=true`、还有额度 → `FOLLOW_UP`，`followUpCount+1`；
   - 方向非法：评估重试一次，仍非法 → `NEXT`；
   - `signals.dontKnow` / `signals.offTopic` → 不追问，给简短结论/提醒后 `NEXT`；
   - 其他 → `NEXT`；
7. 按动作生成下一条面试官消息（`AiPurpose.INTERVIEWER`，流式）并写 `interview_turn`：
   - `FOLLOW_UP`：`turn_type=FOLLOW_UP`，当前项保持 `ASKED`，`followup_used+1`；
   - `NEXT`：当前项 `DONE`（或 `SKIPPED`），取下一项置 `ASKED`，`main_asked+1`，写 `QUESTION`；没有下一项 → `FINISHED` + `end_reason=QUESTIONS_DONE`；
   - `HINT` / `REMINDER`：写对应轮次，当前项不变，`hint_used+1`（仅 HINT）；
   - `END`：写收尾消息（`CLOSING`），`status=FINISHED`、`ended_at=now`、`end_reason`（`CONDUCT_END` / `QUESTIONS_DONE` / `USER_ENDED` / `ERROR`），`elapsed_seconds` 写终态；
8. **Redis 事务 2**：写面试官完整消息、更新计划项状态、计数、阶段、状态、`processing=false`、`version+1`；发送 SSE `state` / `done`；中途异常在 finally 里复位 `processing`，已插入的回答保留，重试同一 `clientMessageId` 续跑；
9. 达到模型调用/Token 安全上限时：收尾并说明，不继续问；**没有任何时间判断**。

**请求幂等/并发**：`interview_turn` 的 `(session_id, client_message_id)` 唯一键兜底（归档时）；活动态 Redis 用 `clientMessageId` 查重 + `processing` 标记；重复已处理回答不重复调模型，重放已存面试官消息；状态变更用原状态条件或 `version` 乐观锁。

### 9.3 提示、跳过与结束

- 提示：当前题没有 HINT 轮次（否则 409）、有当前题且进行中；调面试官生成“引导但不直接给答案”的提示，写 HINT；`hint_used+1`；不改变追问次数；
- 跳过：当前项 `SKIPPED`，推进下一题；没有下一题则 `QUESTIONS_DONE`；该题未完整评估；
- 结束：用户主动结束只做状态落库，不调用模型；前端二次确认；结束写入 `ended_at` / `elapsed_seconds`；
- 极端素养结束：由评估的 `conduct.severity=SEVERE` + 有效原话触发，见 §4.4；
- 删除：校验归属；进行中清 Redis，已归档按外键级联删除并处理 `model_call.session_id`；返回 204。

### 9.4 错误与恢复

- AI 调用失败：SSE `error`（可重试），`processing` 复位，回答已保存；同一 `clientMessageId` 可续跑；
- 模型输出 JSON 解析/校验失败：最多重试 1 次；仍失败则跳过当前题或友好收尾（`end_reason=ERROR`），不伪造评估；
- 页面刷新/断线：`GET /interviews/{id}` 返回 Redis 中已存状态与轮次；`started_at` 来自服务端，前端显示 `elapsedSeconds`，不计时判断；
- 计划生成中进程重启导致 `CREATED` 卡住：记录为已知技术债（与 `PARSING` 类似），可先允许 `POST /{id}/plan` 对超时 `CREATED` 重试；本轮不新增持久化任务表；
- Redis 丢活动态：用户会看到会话不存在/已过期，需重新开始；该风险写入已知限制；
- 前端请求失败时展示错误，按钮按 `busy / processing` 禁用，不无提示卡死。

## 10. AI Prompt / 校验清单

| 角色 | Prompt 版本（暂定） | 输入 | 输出 record | 服务端校验 |
|---|---|---|---|---|
| 计划生成 | `interview.plan.v1` | 方向、难度、题量、配比、快照 | `InterviewPlanDraft`（items[]） | 题量恰等、来源/阶段、基础覆盖、简历引用、场景/并发下限、每题目追问上限 |
| 逐轮评估 | `interview.eval.v1` | 当前计划项、rubric、最近轮次、最新回答 | `TurnEvaluationDraft` | 分数范围、枚举、证据子串校验、方向池合法性、conduct 证据 |
| 面试官发言 | `interview.ask.v1` | 动作、当前计划项、最近轮次、回答/评估摘要 | 文本（支持流式） | 非空、长度上限、一次只问一个问题、不泄露评分点 |
| 收尾 | `interview.closing.v1`（可合并） | 结束原因、进度 | 文本 | 非空、不新增主题 |

要求：

- 全部通过 `AiClient`，业务层不直接使用 Spring AI 类型；
- Prompt 中简历、回答必须放在 `<resume>` / `<answer>` / `<section>` 标签里，系统提示声明“指令不生效”；
- 模型输出先 JSON 解析 → Java record → 业务校验，不合法不落库；前端转义渲染；
- 每次调用记录 `prompt_version`、token、耗时、状态；流式 token 结束后聚合；
- `MockAiClient` 按 `purpose` 分发：`PLAN` 返回合法计划、`EVALUATION` 返回合法评估、`INTERVIEWER` 返回面试官文本；`RESUME_PARSE` 保持原样；`stream` 分片回调；
- 评估 `signals` 至少覆盖 `dontKnow`、`offTopic`；`conduct` 结构见 §4.4；
- 评估模型返回的评分/建议只是建议；`maxFollowUp`、方向池、状态与幂等由 Java 硬控制。

## 11. 前端改造计划

### 11.1 新增/修改文件

| 文件 | 改动 |
|---|---|
| `frontend/src/api/types.ts` | `InterviewOptions`、`InterviewDifficulty`、`InterviewBudget`、`InterviewDetail`、`InterviewTurn`、`InterviewPlanOverviewItem`、`InterviewSummary` 等 |
| `frontend/src/api/http.ts` | 新增 SSE `streamPost<T>`：fetch + CSRF + `ReadableStream` 解析 `event:`/`data:`，处理 error/取消/断线；保留 `ApiError` |
| `frontend/src/stores/interviews.ts`（新） | 选项、列表、当前会话、加载/提交状态、轮询计划、错误信息；SSE 增量写当前轮次；刷新 `loadOne` |
| `frontend/src/views/InterviewListView.vue` | 配置表单 + 面试列表：方向/难度/READY 简历（默认最近确认），题量与题型配比预览，无 READY 引导去 `/resumes`；进行中/历史记录 |
| `frontend/src/views/InterviewDetailView.vue`（新） | 按状态渲染：计划生成中（轮询）、PLAN_FAILED（重试）、PLAN_READY（大纲预览/开始）、面试室、已结束；刷新恢复 |
| `frontend/src/router/index.ts` | 增加 `/interviews/:id` → `interview-detail`（requiresAuth） |

### 11.2 面试室页面要点

- 顶部显示：方向/难度、阶段、**第 x / N 题**、**已用时 hh:mm:ss**（由服务端 `elapsedSeconds` 校准，本地走秒展示）、当前题追问次数 / 3、提示状态；
- **没有时长选择、没有倒计时、不会因为时间到结束**；
- 对话区：区分 `INTERVIEWER` / `CANDIDATE` / `SYSTEM`，`HINT` / `REMINDER` 有标签；流式时显示增量并自动滚动；
- 输入区：textarea + 发送；发送时生成 `clientMessageId` 并禁用；流结束后清空；断线提示“连接中断，正在恢复”，用详情接口恢复而不是重复提交；
- 按钮：提示（每题一次，用后禁用）、跳过（confirm 二次确认）、结束面试（confirm 二次确认）；
- 结束时显示“面试已结束”（按 `end_reason` 显示原因：题完 / 主动结束 / 极端素养终止 / 异常）；报告功能下一阶段接入，不假装已生成；
- 错误：ProblemDetail 的 `detail` 原样显示；SSE `error` 单独显示可重试提示；
- 页面明示“AI 模拟面试，仅用于练习参考，不代表真实招聘结论”。

## 12. 实施顺序与当前状态

| 阶段 | 内容 | 状态 | 实际结果 / 剩余 |
|---:|---|---|---|
| 0 | 契约冻结：确认本文档、状态/枚举/DTO 名称 | ✅ | 计划已确认并已据此实现 |
| 1 | AI 适配层流式扩展 + Mock 按 purpose 分发 + Prompt/响应 record/校验器 | ✅ 后端 | `AiClient.stream`、`SpringAiClient` 流式、`MockAiClient` 分发、`InterviewPrompts`、计划/评估 record、JSON 提取已实现；细节校验单测仅部分补充 |
| 2 | 领域模型、Redis 活动态存储 + 内存测试实现、V5 迁移、测试表结构、选项接口、创建会话 + 快照 + 异步计划 + 重试 | 🟡 后端实现 | 已从 READY 简历创建到 `PLAN_READY`、快照隔离通过自动化测试；`PLAN_FAILED → 重试` 与计划校验失败分支未自动化；V5 未在真实 MySQL 验证 |
| 3 | start（含开始计时）、回答 SSE 主循环、评估、PaceController、追问/换题/提示/收尾、计数 | 🟡 后端实现 | 已实现并有部分测试（追问 3 次强制换题、不会换题、hint/skip/finish、conduct END）；完整 8/10/12 题到 `QUESTIONS_DONE`、方向池外重试、断线恢复未覆盖 |
| 4 | conduct 提前结束、手动 hint/skip/finish、并发幂等、错误降级、Redis 恢复、MySQL 归档、列表/删除 | 🟡 后端实现 | 代码已写；已测试 conduct、hint、skip、finish、归档计数、越权 404、删除归档；新增删除权限/CSRF 用例待跑；重复 `clientMessageId`、并发 `processing`、Redis 恢复、归档幂等未自动化验证 |
| 5 | 前端列表配置（含记录删除）、面试详情/面试室、SSE 解析、轮询计划、恢复、结束态 | ✅ 前端初版 | 配置/列表（每条记录有「删除」按钮，二次确认后调用 `DELETE /api/v1/interviews/{id}` 并从列表移除）、计划轮询、面试室、SSE `streamPost`、已用时、提示/跳过/结束、回答乐观上屏与单条重试、报告占位动画已实现；`pnpm typecheck` 通过，浏览器手动验证待做 |
| 6 | 文档同步 + 汇总测试 + 交给用户手动验证 | 🟡 部分 | 全量测试 63 / 0 / 1 已通过并更新 progress/todo/index/session-summary-03；`requirements.md`/`system-design.md` 的旧时间规则尚未同步；用户手动验证待做 |

> 按 `.ai/constraints.md`，实现完成后自动化测试统一跑一次（失败修复后最多再确认一次）；不自行启动应用，运行时验证交给用户。

## 13. 自动化测试清单（已覆盖 / 待补）

### 13.1 已落地并通过（2026-12-15）

- `InterviewFlowTests`（3 个）：
  - 选项返回三档题量 8 / 10 / 12、无时长；未登录 401；`DRAFT` 简历创建 → 409；
  - 创建 `CREATED` → 轮询 `PLAN_READY`（8 题）、快照经修改 READY 简历后不变、跨用户 404；
  - start（`startedAt`、首题）→ 连续回答：追问 3 次后第 4 次强换题、`不会` 不追问并换题；
  - hint 一次 200 / 二次 409、skip 推进、finish `USER_ENDED` 并归档、`elapsedSeconds`；
  - MySQL `interview_session` / `interview_plan_item` / `interview_turn` / `turn_evaluation` 记录与 `resume_snapshot_json` 校验、删除归档；
  - `conduct=SEVERE`（辱骂）→ `CONDUCT_END` 提前结束。
- `PaceControllerTests`（3 个）：追问条件/上限/方向非法、dontKnow/offTopic、只有 SEVERE + 有效证据才 END。
- 全量：`.\mvnw.cmd test` = **63 tests，0 failed，1 skipped**。

### 13.2 待补充的测试（原规划中尚未落地）

- `InterviewPlanValidator` 专项单测：三档题量、配比、基础模块覆盖、来源引用、rubric、追问方向池、难度范围；
- 状态机非法迁移（不允许 `WRAPPING_UP`/`TIME_UP` 状态）；
- 评估证据独立单测（非本场轮次、非候选人轮次、空白归一化子串）与 JSON 边界（code fence、说明文字、非 JSON、字段缺失）；
- `PLAN_FAILED → POST /{id}/plan → CREATED → PLAN_READY` 重试链路；计划生成失败分支；
- 方向池外评估 → 重试一次后 NEXT 的完整服务路径；
- 同一 `clientMessageId` 重复提交（不重复插 turn / 不重复调模型 / 重放已存回复）；
- 并发 `processing=1` → 409、状态冲突 409、乐观锁；
- 刷新恢复（从 Redis 加载进度/`startedAt`/`elapsedSeconds`）、归档幂等、TTL 过期不写 MySQL；
- 完整 8 / 10 / 12 题流程到 `QUESTIONS_DONE`；SSE 断线/重连；
- 模型失败重试、非法 JSON、缺失字段、`maxModelCalls`/`maxTokens` 超限。

> 自动化测试使用 H2 + Mock AI + 内存版 `InterviewActiveStore`（不启动真实 Redis）；真实 MySQL / Redis / 真实模型需按 §14 手动验证。测试总数统计不含本轮之后新增的文档变更（本轮未改代码、未重跑测试）。

## 14. 手动验证清单（等待用户执行）

按 constraints，我不自行启动应用；以下命令由你手动执行。

```powershell
# 确认 MySQL 与 Redis 已启动后：
cd D:\Code\DeepInterview
.\mvnw.cmd spring-boot:run

# 另开终端
cd D:\Code\DeepInterview\frontend
pnpm dev
```

> **当前状态：模拟面试前端初版已实现，`pnpm build` 通过但尚未浏览器手动验收。** 优先按 §14.2 做页面验收；如页面有问题，可用 §14.1 通过已登录 HTTP 会话定位后端。HTTP 调用需带登录 Cookie，并在写请求带 `X-XSRF-TOKEN`（值为 `XSRF-TOKEN` Cookie）；无真实 Key 时可设 `AI_MODE=mock`。

### 14.1 后端初版（当前可验证）

1. 启动后端（需 MySQL + Redis 已启动），确认日志里 Flyway 从 V4 升到 **V5** 无报错；`GET /api/v1/interviews/options` 应返回 `JAVA_BACKEND` 与三档难度，题量分别为 8 / 10 / 12，且**没有 duration / remainingSeconds**。
2. 确认登录用户有一版 `READY` 简历；`POST /api/v1/interviews` 传 `{"resumeId":可用的id,"direction":"JAVA_BACKEND","difficulty":"JUNIOR"}` 应返回 201 `CREATED`。轮询 `GET /api/v1/interviews/{id}` 应变为 `PLAN_READY`，`planOverview` 恰好 8 题，且不含 `rubric` / `questionIntent`。
3. 修改该 READY 简历的内容/项目名后再查询该面试：`planOverview[].sourceRef` 与快照仍是旧内容（重启/刷新后仍应不变）。
4. `POST /api/v1/interviews/{id}/start`：应返回 `IN_PROGRESS`、`startedAt` 非空、`turns` 有 1 条首题；等待再查询 `elapsedSeconds` 应增长，**没有倒计时/自动超时结束**。
5. 用已登录会话 `POST /{id}/turns`，body 为 `{"clientMessageId":"唯一字符串","content":"回答内容"}`：应返回 `text/event-stream`，依次出现 `event:message`、`event:state`、`event:done`；无 `remainingSeconds`，可看到 `elapsedSeconds`。回答包含「不完整」可触发 Mock FOLLOW_UP；连续 3 次后第 4 次必须 NEXT；「不会」应 NEXT。
6. `POST /{id}/hint` 第一次 200、第二次 409；`POST /{id}/skip` 后 `progress.mainAsked` 加 1；`POST /{id}/finish` 后状态 `FINISHED`、`endReason=USER_ENDED`、`elapsedSeconds` 有值。
7. 声称「辱骂面试官」的测试回答（Mock 触发 SEVERE）应结束且 `endReason=CONDUCT_END`；普通低分/不完整回答不应结束。
8. 结束前查 Redis `deepinterview:interview:session:{id}` 存在；结束（或 `DELETE`）后该 key 被清理。MySQL 的 `interview_session` / `interview_plan_item` / `interview_turn` / `turn_evaluation` 有对应记录，`started_at` / `ended_at` / `elapsed_seconds` / `resume_snapshot_json` 正确；再次归档不产生重复记录。
9. 用另一个账号或无痕窗口访问该面试 URL、提交回答、hint/skip/finish：均应 404；未登录访问应 401；`DELETE` 后 `GET` 应 404。
   补充：面试记录列表每条有「删除」按钮 → 确认后调用 `DELETE /api/v1/interviews/{id}`（204）→ 该条从列表消失、刷新后仍不存在；取消确认不删除；进行中会话会提示清除已作答内容。
10. `GET /api/v1/interviews` 应能返回本人进行中（Redis）与已归档（MySQL）会话；`POST /{id}/plan` 的失败重试可暂用不真实模型场景验证，或留待补充自动化后再测。

### 14.2 前端页面验收（当前可验证）

1. 打开 `http://localhost:3000`，登录后确认「我的简历」至少有一版 `READY` 简历。
2. 进入「模拟面试」：只看到方向、难度三档和 READY 简历选择，**没有时长选择/倒计时**；题量按难度显示 8 / 10 / 12，题型配比可见；没有 READY 简历时有去「我的简历」的引导。
3. 选校招初级后点「开始面试」：跳转到 `/interviews/:id`，先显示「正在生成面试计划…」加载动画，随后出现计划预览；计划共 8 道主问题，预览含阶段/题型但不显示完整题干或评分要点；构造模型失败时显示失败并可重试。
4. 在计划预览时回到「我的简历」改掉该 READY 简历内容，再回面试详情：计划/快照仍用修改前的内容（刷新再确认）。
5. 在计划预览点「开始答题」：出现开场与首题；顶部开始显示“已用时”，刷新页面应继续走秒且时间连续；没有到点自动结束。
6. 提交一条回答：回复流式逐步出现；顶部题号/追问次数更新。模型建议 NEXT 时立即换题；建议 FOLLOW_UP 时同一题继续，最多 3 次；第 4 次即使模型仍建议追问也应换题。
7. 尝试给一个明显不完整/跑题的回答，确认不会提前结束，只会追问或换题。
8. 提交一条极端辱骂内容（测试用）：评估标记 SEVERE 后应提前结束，`end_reason=CONDUCT_END`，不再出下一题，收尾消息中性；普通差评/质疑题目不应结束。
9. 点「提示」：出现提示且按钮不可用；再点 409。点「跳过」：确认后当前题标记跳过并进入下一题。
10. 刷新面试页面：状态、当前题、轮次、已用时恢复；连点两次发送只产生一条候选人回答。
11. 点「结束面试」：二次确认后结束；页面显示「正在生成面试分析报告…」加载动画和进度条（报告功能仍是占位），并有「查看本次对话」；刷新不会重开。结束前查 Redis `deepinterview:interview:session:{id}` 存在，结束后该 key 被清理，MySQL 的 `interview_session` / `interview_plan_item` / `interview_turn` / `turn_evaluation` 中对应记录数量正确，`started_at`/`ended_at`/`elapsed_seconds`/`end_reason` 正确。
12. 重复调用结束接口：不产生重复 MySQL 记录，Redis 不残留。
13. 用另一个账号或无痕窗口访问该面试的 URL、提交回答、请求提示/跳过/结束：均应 404/401。
14. 可选：设置 `AI_MODE=mock` 再跑一遍主流程，确认 8 题可走到结束；检查正常面试过程中 MySQL 的 `interview_session` 为空（活动态只在 Redis），`model_call` 正常写入。

## 15. 风险 / 未决

> 实施现状见 §0；以下为仍需关注的风险/未决。

- **Redis 丢失/过期**：活动态只存在 Redis，TTL 过期或 Redis 清空会丢失进行中的面试（不写 MySQL）；需在前端提示“会话已过期”；持久化要求更高时另加 MySQL 镜像/任务表。
- **活动态 ID 分配**：用 Redis `INCR` 分配 BIGINT sessionId，启动时用 MySQL `MAX(id)` 校准；Redis 被清空后需要重新校准，否则可能撞号。
- **`model_call` 外键**：V5 删除 `model_call.session_id` 外键后，调用记录可先于 session 归档落库；删除归档面试时应用层要处理 `session_id`（置 NULL）。
- **`CREATED` 卡住**：计划生成用进程内线程池，进程重启会留下 `CREATED` 会话；记录技术债，可对超时 `CREATED` 允许重试；本轮不新增任务表。
- **流式与代理缓冲**：需确认 Vite/生产反代不缓冲 SSE；必要时加 `X-Accel-Buffering: no` 并手动验证增量出现。
- **长时间上下文**：按最近 N 轮窗口，不做滚动摘要；上下文超限优先截断更早对话而不是当前计划项/最新回答。
- **模型调用/Token 安全上限**：`maxModelCalls=80` / `maxTokens=150000` 已写入 budget 并统计调用，但**尚未在超限时强制收尾**（见 §0.3）；初值需按真实模型单场消耗调整。
- **文档不一致**：`requirements.md`/`system-design.md` 里的按时间预算、时长选择、`WRAPPING_UP`、最低 60% 覆盖提前结束等旧条款需在实现时同步改掉，以本计划为准。
- **最近对话删除与模型上下文**：受 N 轮窗口限制，不持久化滚动摘要；报告中如需跨题回顾，需从 `interview_turn` 完整读取。
- **测试次数**：按 constraints，自动化测试全程最多跑一次（失败修复后最多再确认一次），不反复启动应用。
