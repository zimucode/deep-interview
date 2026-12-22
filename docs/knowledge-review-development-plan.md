# 知识树与掌握度模块开发计划（v0.1 草案，待开工）

> 日期：2026-12-17。状态：**方案已与用户确认，未实施**；报告分析初版仍在完善，本模块排在其后。
> 范围：用户级模型接入 → 岗位技能树 → 报告到知识点的证据映射 → 掌握度 → 知识复习页。
> 依据：[报告开发计划](report-development-plan.md)、[模拟面试开发计划](interview-development-plan.md)、[系统设计](system-design.md) 中 v0.2 复习提醒的预留。

## 1. 目标与定位

**第一性原理：产品不承诺「押中面试题」，只帮用户看清「离该岗位复习到位还差多远」。** 真人面试官的问题不可预测，能控制的是让用户尽量覆盖该岗位该会的全部内容，并知道哪些还没被检验、哪些已暴露薄弱。因此知识树是「岗位能力地图」，面试是「地图上的抽样」，掌握度是「抽样结果在地图上的投影」，复习是「主动照亮整张地图」。

把「模拟面试 → 报告分析」产出的逐题结论，映射到岗位技能树，形成每个知识点的「覆盖情况 + 掌握情况」，引导用户补全复习地图。

- 报告模块是**证据层**：只产出可追溯到计划项的逐题结论，不负责掌握度。
- 知识树模块是**目录层**：定义一个岗位需要会什么，内容全部由数据驱动。
- 掌握度模块是**聚合层**：把历次报告的证据保守地汇成水平判断，重点区分「已覆盖」与「未考察」。
- 复习页是**消费层**：以「覆盖度 + 风险」为主视图——未考察（未知风险）与薄弱（已知缺口）优先，而不是只展示得分。

## 2. 已确认的关键决策

| 决策 | 结论 | 理由 |
|---|---|---|
| 技能树的存储 | 固定表 + 固定列 + `attrs_json` 动态字段 | 不运行时建表，兼容 Flyway 只增不改、H2 测试、三方 schema 同步 |
| 技能树的层级 | `parent_id` 自引用，任意层级 | 不同岗位深度不同，叶子节点才是可考察知识点 |
| 技能树的来源 | 内置模板 + 用户接自己的模型后描述岗位生成 | 开源自部署，没有管理员端；内置 Java 后端树作为模板 |
| 树的归属 | 内置树全局可见，生成树归生成者个人 | 无角色权限体系，只做归属校验 |
| 知识点绑定时机 | 计划生成时绑定稳定节点编码，报告阶段零映射 | 主问题与追问共用同一知识点，归属在出题时已确定 |
| 掌握度口径 | 单场只算证据，不下结论；两个维度展示 | 避免一两道题就断言「掌握」 |

## 3. 数据模型

新增迁移 `V7__add_skill_tree.sql`，同步 `sql/init.sql` 与 `src/test/resources/db/test-schema.sql`。

| 表 | 关键列 | 说明 |
|---|---|---|
| `skill_tree` | `user_id`（空 = 内置）、`direction`、`level`、`name`、`schema_json`、`source`（BUILTIN / AI_GENERATED）、`status`（GENERATING / DRAFT / ACTIVE / DISABLED）、`version` | 一行一棵岗位技能树；`schema_json` 定义该树节点的自定义字段（key、label、type、required） |
| `knowledge_node` | `tree_id`、`parent_id`、`code`、`name`、`aliases_json`、`node_type`（CATEGORY / LEAF）、`attrs_json`、`sort_order` | 树内 `code` 唯一；重新生成走新版本并沿用编码，旧掌握度可对上 |
| `user_ai_config` | `user_id` 唯一、`provider`、`base_url`、`model`、`encrypted_api_key` | 用户级模型接入，Key 加密存储、不回显 |
| `interview_session` | + `skill_tree_id` | 面试绑定的树，报告与掌握度以它为准，不读「最新树」 |
| `interview_plan_item` | + `knowledge_node_id` | 计划生成时写入的节点 code 对应主键；主问题与追问共用 |
| `report_knowledge_assessment` | `report_id`、`session_id`、`plan_item_id`、`knowledge_node_id`、`outcome`、`difficulty`、`followup_count`、`hint_used`、`rubric_hit_rate`、`gaps_json`、`evidence_json` | 单场证据，随报告级联删除 |
| `user_knowledge_mastery` | `user_id` + `knowledge_node_id` 唯一、`level`、`evidence_count`、`session_count`、`last_session_id`、`last_assessed_at` | 聚合缓存，可由证据明细重算 |

`outcome` 取值：`STRONG_PASS / PASS / PARTIAL / FAIL / UNASSESSED`。
`level` 取值：`WEAK / NEEDS_PRACTICE / PRELIMINARY / MASTERED / UNKNOWN`。

## 4. 用户级模型接入（前置）

- `AiClient` 按用户路由：有个人配置走个人模型，否则回落应用级配置；`AI_MODE=mock` 照常可用。
- 每次调用照常写 `model_call`，模型名记实际使用的模型。
- **需修改 `constraints.md` §3 密钥规则**：应用级 Key 只从环境变量读取；用户级 Key 加密入库、不进日志、不回显、不写入任何文档。
- 简历解析、面试计划、报告生成默认也走用户自己的模型（成本归自己），应用级 Key 作为兜底。

## 5. 技能树生成流程

1. 用户在知识树页填写岗位名称、级别、JD 或一句话描述 → 异步生成（202 + 轮询），树状态 `GENERATING`。
2. 模型输出字段定义 + 节点树。服务端校验：编码唯一、层级与节点数上限、叶子节点必须可被一道题考察、名称不重复；不合格不落草稿，保留 `DRAFT` 可重试。
3. 校验通过以 `DRAFT` 落库，用户可增删改节点、调整字段；确认后 `ACTIVE`。
4. 同一用户的同一岗位编码只允许一棵 `ACTIVE` 树；面试创建时只能选 `ACTIVE` 树。
5. 内置 Java 后端树由迁移脚本写入（`BUILTIN`，约 12 个模块：Java 基础、集合、并发、JVM、Spring、MySQL、Redis、消息队列、分布式、计算机网络、操作系统、设计模式与系统设计），作为模板与开箱体验。

## 5.5 抽题覆盖策略（避免同简历多场重合）

问题：面试计划由模型生成，模型没有「该用户历史考过什么」的记忆，同一份简历多次面试会倾向重复出高频考点，导致掌握度数据集中在少数节点。

原则：**不是彻底去重**——掌握度需要重复验证（「已掌握」要求 ≥2 场独立正向证据，薄弱点也要复测）。目标是「控制重合 + 保证覆盖 + 保留必要的复测」。

- **短期（不依赖知识树）**：生成计划时，从归档的 `interview_plan_item` 查该用户该方向下最近 N 场的 `knowledge_point`，作为「近期已问知识点」传给计划模型，要求优先避开，必须重复时换角度/深度。局限是自由文本去重不可靠。
- **中期（知识树 + 掌握度之后）**：从 `user_knowledge_mastery` 读该用户在本树下的节点分布，按桶给计划模型优先级权重：未考察最高、薄弱次之、待巩固居中、已掌握最低（偶尔抽到保持手感）。Java 侧保留题型配比、难度、模块覆盖下限等硬约束，权重只做软引导。
- **项目题**：数量由难度定，但具体问点按项目维度轮换——基于简历快照的 `duties / achievements / followupCandidates`，同一项目多次面试不重复问同一个职责/成果点。

## 6. 报告 → 证据 → 掌握度

### 6.1 事件链

`生成计划时绑定知识节点` → 面试逐轮评估（知识点归属已知）→ `面试归档` → 报告 `SUCCEEDED` → 发布 `ReportGeneratedEvent` → 证据判定 → 更新掌握度 → （后续）复习提醒

知识点归属在**计划生成阶段**就已确定，报告阶段不再做映射。

### 6.2 知识点在计划生成时绑定，报告阶段零映射（2026-12-17 确认）

主问题与其追问都挂同一个 `plan_item_id`，而主问题在计划生成时就从会话绑定的技能树取节点。因此：

- **计划生成阶段**：`InterviewPlanPrompt` 从当前树取模块与知识点，模型输出的每个主问题带稳定编码 `knowledgePointCode`；`InterviewPlanValidator` 校验编码在树内，并写入 `interview_plan_item.knowledge_node_id`。
- **面试阶段**：评估器拿到的 `eval_context` 已包含该题的 `knowledgeNodeId / module / knowledgePoint`，**不需要模型再输出知识点名**，只输出逐点命中与得分。
- **报告阶段**：按 `plan_item_id` 聚合评估时，直接读 `knowledge_node_id`，不做文本匹配、不额外调用模型。
- 项目题、情景题不绑定节点（考察的是项目真实性与综合应用），只留在报告中，不进掌握度。
- **仅历史兜底**：无 `knowledge_node_id` 的旧面试，或用旧树、节点已被删除的场次，用「名称/别名文本匹配」降级处理；属于一次性回填路径，不在主流程。

### 6.3 评估即证据：复用面试阶段的逐轮评估（2026-12-17 确认）

面试阶段每次回答都会调评估模型（拿得到 `rubric.corePoints`、题干、最近对话），报告阶段不再逐题重读对话重新分析，而是把评估改造成证据单元：

1. **评估 Prompt 升 v2**（`interview.eval.v2`）：`TurnEvaluationDraft` 增加 `rubricHits: [{point, hit, quote}]`。`point` 必须原样来自 `corePoints`（服务端白名单校验），`quote` 复用现有证据校验；写入 `turn_evaluation` 已有的 `hit_points_json` / `missed_points_json`（V2 建表时已留，不用加列）。不新增调用次数。
2. **报告阶段聚合**：每题合并该题所有轮次的评估——任一轮命中即命中并取对应 quote，全部未命中记遗漏；`signals.dontKnow / offTopic`、跳过、用过提示、未作答用于判 `UNASSESSED`；行为观察取评估中的 `conduct`。打分以要点命中为主，`turn_evaluation.score` 只作参考（面试评估偏“决定追问还是换题”，口径偏宽容）。
3. **模型调用只在整体表达**：整场 1~2 次调用把结构化结论写成可读文本（逐题 strengths / gaps / improvement + 整体摘要 + 最多 3 条优先改进），替代原本每题一次的分析调用。
4. **旧数据回退**：v1 评估没有命中点，历史会话走原有逐题重分析路径或只展示分数与证据；新老两条路径并存。

| 信号 | 结果 |
|---|---|
| 未作答 / 跳过 / 用过提示 | `UNASSESSED`，不计入证据 |
| 评分点全部命中，追问下仍守住 | `STRONG_PASS` |
| 核心点基本命中，追问后露出薄弱 | `PASS` |
| 命中约一半，有明显遗漏 | `PARTIAL` |
| 核心点基本未命中 / 明确不会 | `FAIL` |

### 6.4 掌握度聚合

- 单场最多把一个节点推到「初步掌握」。
- 「已掌握」需要 ≥2 场独立正向证据，且至少一场难度不低于树的级别。
- 一次 `FAIL` 把「初步掌握」降回「待巩固」；「已掌握」需第二次负向证据才降级。
- 展示永远带证据说明（几场、最近一场时间）；未考察显示灰色，不按 0 分计。
- 掌握度可由证据明细重算；删除面试级联删除证据后重算相关节点。

## 7. 接口与页面

| 方法 | 路径 | 语义 |
|---|---|---|
| GET / PUT | `/api/v1/ai-config` | 读取（不回显 Key）/ 保存个人模型配置 |
| GET / POST | `/api/v1/skill-trees` | 我的树列表 / 发起生成（202） |
| GET / PUT | `/api/v1/skill-trees/{id}` | 树详情（含 schema）/ 编辑草稿节点 |
| POST | `/api/v1/skill-trees/{id}/confirm` | DRAFT → ACTIVE |
| GET | `/api/v1/review/overview?treeId=` | 模块与节点的掌握度、优先复习清单 |
| GET | `/api/v1/review/nodes/{id}` | 节点内容（按 schema 动态字段）+ 历史作答证据 |
| GET | `/api/v1/reports/{sessionId}` | 原接口增加 `knowledge` 数组 |

前端：用户中心增加模型接入页；新增知识树页（列表、生成表单、草稿编辑）；新增知识复习页；报告详情页增加「知识掌握情况」区块；面试创建表单增加选择技能树。类型集中在 `api/types.ts`，状态放 Pinia store。

## 8. 对现有代码的改动清单

| 位置 | 改动 |
|---|---|
| `.ai/constraints.md` §3 | 密钥规则增加用户级 Key 条款 |
| `ai/AiClient`、`SpringAiClient`、`MockAiClient` | 按用户路由；新增用户配置解析与 Key 解密 |
| `interview/web`、`InterviewService` | 创建面试时校验并保存 `skillTreeId`（必须 ACTIVE、本人可见） |
| `interview/ai/InterviewPlanPrompt` | 模块与知识点改从绑定的树取，输出 `knowledgePointCode`，版本号递增 |
| `interview/ai/TurnEvaluationDraft`、`interview/service/InterviewPrompts` | 评估输出增加 `rubricHits`，`EVALUATION_VERSION` 升 `interview.eval.v2` |
| `interview/service/InterviewService` | `processAnswer` 校验 `rubricHits` 并写入 `hit_points_json` / `missed_points_json` |
| `interview/service/InterviewPlanValidator` | `normalizeBasicModule` 由硬编码白名单改为按树匹配编码与别名；校验并写入 `knowledge_node_id` |
| `interview/service/InterviewArchiveService` | 归档写 `skill_tree_id` 与 `knowledge_node_id` |
| `report/service/ReportJobRunner`、`report/service/ReportGenerator` | 报告阶段改为从 `turn_evaluation` 聚合逐题结论（v1 评估回退原路径）；报告成功后发布 `ReportGeneratedEvent` |
| `report/web/ReportDtos` | 详情增加 `knowledge` |
| 新包 `skilltree/{domain,mapper,service,web}` | 树与节点的生成、校验、编辑、确认 |
| 新包 `review/{domain,mapper,service,web}` | 证据判定、掌握度聚合、复习接口（不含知识点映射） |
| `db/migration/V7`、`sql/init.sql`、`test-schema.sql` | 三方同步新表与新列 |
| 前端 `api/types.ts`、`stores/`、`views/`、`router/` | 新页面与报告区块 |
| `docs/requirements.md`、`system-design.md`、`todo.md`、`progress.md`、`.ai/project-index.md` | 同步需求、设计与索引 |

`ReportContent`、`PerQuestionAnalysis`、`report_job_step` 的结构保留，逐题结论的数据来源由重读对话改为聚合面试评估（见 6.3）。

## 9. 开发顺序

1. 用户级模型接入（最小版：配置表 + 路由 + 约束修订）。
2. 技能树：两张表 + 生成/校验/编辑/确认 + 内置 Java 后端模板 + 面试绑定树。
3. 报告 → 证据 → 掌握度：事件、映射、判定、聚合、复习接口；历史报告回填。
4. 前端：模型接入页、知识树页、复习页、报告页掌握度区块。
5. 后续：针对薄弱节点再练一场（创建面试时传聚焦节点）、复习提醒、PDF 报告附掌握度。

## 10. 测试与验收

- 规则：映射只接受树内编码；未作答/跳过/提示不计证据；「已掌握」必须两场；单场 `FAIL` 不把「已掌握」直接打成薄弱；删除面试后重算正确。
- 树：编码重复、层级过深、叶子为空、非本人树不可见/不可用于面试；非 ACTIVE 树不能选。
- 归属：跨用户读树、读复习、改配置一律拒绝；Key 任何接口与日志不回显。
- 自动化测试最多跑一次；不自行启动应用；真实模型与真实 MySQL 由用户手动验证。
