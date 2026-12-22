# 报告 × 知识掌握度 执行计划（执行层专用）

> 日期：2026-12-17。**执行层唯一入口**：按顺序执行，禁止跳步、禁止顺手重构无关代码。
> 执行前必读：`.ai/project-index.md`、`.ai/constraints.md`、`.ai/mistakes-fixes.md`、`docs/knowledge-review-development-plan.md`。
> 本计划按依赖排序：**第 1 部分 地基 → 第 2 部分 面试层 → 第 3 部分 报告层 → 第 4 部分 知识树收尾**。

---

# 0. 总览

## 0.1 数据流

```
个人模型接入 + 知识树（地基）
  → 面试计划生成（绑定知识节点）
  → 面试逐轮评估（输出 rubricHits 逐点命中 + score）
  → 归档 turn_evaluation（hit_points / missed_points / evidence / score / signals）
  → 报告任务：按题聚合评估（纯 Java）→ 批量表达（1 次模型）→ 整体汇总（1 次模型）
  → report SUCCEEDED → 证据判定 → 掌握度聚合 → 复习页
```

## 0.2 已确认决策（不得推翻）

| 决策 | 结论 |
|---|---|
| 评估即证据 | 报告阶段不再逐题重读对话重新分析，只聚合面试评估 |
| 报告调用次数 | 批量表达 1 次 + 整体汇总 1 次，硬上限 4 次 |
| 知识点绑定 | 计划生成时绑定稳定节点编码，报告阶段零映射；主问题与追问共用同一节点 |
| 掌握度 | 单场只算证据；未作答/跳过/提示不计；已掌握需 ≥2 场独立正向证据 |
| 复习主视图 | 覆盖度 + 风险（未考察与薄弱优先），不把未考察当 0 分 |
| 知识树存储 | 固定表固定列，岗位差异在节点树 + `attrs_json`，不运行时建表 |
| 依赖边界 | 评估 v2 与报告聚合 v2 不依赖知识树；计划绑定节点、掌握度、抽题依赖知识树 |

## 0.3 执行规则（硬约束）

1. Java 17 / Spring Boot 4.1.3 / MyBatis / Flyway；前端 Vue 3 `<script setup>` + TS + Pinia + pnpm。
2. **不自行启动应用**，不做真实 MySQL/模型实测。
3. 表结构变更只新增 Flyway 迁移，不修改 V1~V6；新增后同步 `sql/init.sql` 与 `src/test/resources/db/test-schema.sql`。
4. 每次模型调用必须走 `AiClient` + 写 `model_call`；改 Prompt 必须递增版本号。
5. 注释/文档中文，命名英文，沿用 `模块/{domain,mapper,service,web}`；前端类型集中 `api/types.ts`。
6. 错误统一走 `ApiExceptionHandler` ProblemDetail；资源接口做归属校验。
7. 编译自检可用 `.\mvnw.cmd -q compile`；**全量测试 `.\mvnw.cmd test` 全程只跑一次**，修复失败后最多再跑一次。
8. 完成后更新 `docs/progress.md`、`docs/todo.md`、`.ai/project-index.md`，阶段结束写 `.ai/sessions/session-summary-NN.md`。
9. 不删/改用户已有文件；不做 git 操作。

---

# 1. 地基（先做）

> 目标：把「个人模型接入 + 知识树数据模型」先定下来，供后续面试绑定节点、掌握度、抽题复用。
> **当前执行范围：只执行 1.1（个人模型接入·多供应商版）**。1.2 / 1.3（知识树）暂缓，种子数据待计划层审核后另行提供。

## 1.1 个人模型接入（多供应商版，本轮唯一执行任务）

### 1.1.0 产品形态（对齐参考截图）

个人中心新增「模型接入」区块，形态为**供应商卡片墙**：

- 预置供应商 7 个：DeepSeek、Qwen（阿里百炼）、OpenAI、Kimi（月之暗面）、智谱 GLM、MiniMax、小米 MiMo；另有「自定义提供商」（任意 OpenAI 兼容端点）。
- 每张卡片显示：供应商标识（**用首字母彩色圆角块，不引入图标库/品牌图片资源**）、名称、接入状态徽标（`已接入`＝已保存配置且最近测试通过 / `未接入`＝无配置 / `待验证`＝已保存未测试或测试失败）、Base URL（已接入时显示）。
- 默认供应商卡片额外显示「默认」徽标；全站面试/报告/生成树等用户级调用走默认供应商。
- 右上角「添加模型」按钮 → 弹窗：选供应商（预置带出默认 Base URL，可改）、模型名、API Key；保存后可选立即「测试连接」。
- 已接入卡片操作：编辑（Key 留空＝沿用旧 Key）、测试连接、设为默认、删除。
- **API Key 永不回显**：编辑弹窗 Key 输入框始终为空，placeholder 提示「留空则保留已保存的 Key」。

### 1.1.1 数据模型

**新迁移** `src/main/resources/db/migration/V7__add_user_ai_provider.sql`：

```sql
CREATE TABLE IF NOT EXISTS user_ai_provider (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  provider VARCHAR(50) NOT NULL COMMENT 'DEEPSEEK/QWEN/OPENAI/KIMI/GLM/MINIMAX/MIMO/CUSTOM',
  base_url VARCHAR(500) NOT NULL,
  model VARCHAR(100) NOT NULL,
  encrypted_api_key TEXT NOT NULL COMMENT 'AES-GCM，base64(iv+密文)',
  status VARCHAR(20) NOT NULL DEFAULT 'UNVERIFIED' COMMENT 'UNVERIFIED / CONNECTED / FAILED',
  last_tested_at DATETIME(3) NULL,
  is_active TINYINT NOT NULL DEFAULT 0 COMMENT '默认供应商，每用户至多一个',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_ai_provider (user_id, provider),
  CONSTRAINT fk_user_ai_provider_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

规则：每用户每供应商一条配置（`CUSTOM` 也仅一条，第一版限制）；`is_active` 唯一性由服务层事务保证（设默认时先清本人其他行再置位）。同步 `sql/init.sql`、`src/test/resources/db/test-schema.sql`。

### 1.1.2 后端（新包 `ai/{domain,mapper,service,web}` 下新增，不动现有 AiClient 接口签名）

**预置目录**：`AiProviderCatalog`（服务端常量）：provider code → 显示名 + 默认 Base URL。默认 Base URL：
DeepSeek `https://api.deepseek.com`、Qwen `https://dashscope.aliyuncs.com/compatible-mode/v1`、OpenAI `https://api.openai.com/v1`、Kimi `https://api.moonshot.cn/v1`、GLM `https://open.bigmodel.cn/api/paas/v4`、MiniMax `https://api.minimaxi.com/v1`、MiMo 留空必填（以用户填写为准）、CUSTOM 必填。provider 合法性以此目录校验。

**加密**：`ApiKeyCipher`（AES-GCM，随机 12 字节 IV，存 base64(iv+密文)）。主密钥环境变量 `AI_CONFIG_MASTER_KEY`（base64 的 32 字节）。`AI_MODE=mock` 时缺失允许启动；real 模式下缺失时「模型接入」相关接口返回明确 ProblemDetail（不阻塞整个应用启动）。Key 明文永不出现在响应、日志、`model_call` 记录中。

**接口**（全部只操作本人，归属校验；错误走 `ApiExceptionHandler` ProblemDetail）：

| 接口 | 行为 |
|---|---|
| `GET /api/v1/ai-providers` | 本人已配置列表：provider/baseUrl/model/status/isActive/lastTestedAt/hasKey，**不含 Key** |
| `PUT /api/v1/ai-providers/{provider}` | upsert：baseUrl/model/apiKey；编辑时 apiKey 为空＝沿用旧密文；新建时必填。保存后 status 重置 `UNVERIFIED` |
| `DELETE /api/v1/ai-providers/{provider}` | 删除；若删的是默认且还有其他配置，自动把最近更新的一条设为默认 |
| `POST /api/v1/ai-providers/{provider}/test` | 用该配置发一次极小探活调用（system「回复 ok」，maxTokens≤8）；成功→`CONNECTED`，失败→`FAILED` 并返回脱敏错误摘要；更新 last_tested_at |
| `POST /api/v1/ai-providers/{provider}/activate` | 设为默认（事务内先清本人其他 is_active） |

**测试调用合规**：走 `AiClient` 体系并写 `model_call`；`AiPurpose` 新增 `CONFIG_TEST`。`AI_MODE=mock` 时 test 直接返回成功（Mock 不真连）。

**按用户路由**：新增 `AiClientRouter.resolveForUser(Long userId)`：
1. `AI_MODE=mock` → 现有 MockAiClient（优先级最高，便于开发/测试）；
2. 本人有 `is_active=1` 的配置 → `UserAiClientFactory` 用其 baseUrl/model/解密 Key 构造 OpenAI 兼容 ChatClient（简单 ConcurrentHashMap 缓存，key＝配置 id+updated_at，配置更新即失效）；
3. 无默认配置 → 回落现有应用级 SpringAiClient。**应用级 Key 仅限开发者本地调试用（环境变量），开源部署默认不配置、不提供站点试用**；未配置时回落等于不可用，由入口前置校验引导用户接入自己的模型。

### 1.1.5 全站调用点切换到用户路由（开源定位，随本轮一起做）

> 目标：所有用户触发的模型调用（简历解析、面试出题/评估、报告、后续生成树）都走「mock > 用户默认供应商 > 应用级可选回落」，部署者可零 Key 提供后端，用户自带模型。

**改动（三个注入点，方法签名已带 userId，不动业务逻辑）**：
- `interview/service/InterviewAgentService.java`：注入 `AiClientRouter`，`complete/stream` 内改为 `router.resolveForUser(userId)` 获取客户端；`ModelCallRecorder` 的 provider/model 取自解析出的客户端（现有写法已如此，保持）。
- `report/service/ReportAgentService.java`：同上。
- `resume/service/AiResumeParser.java`：同上。
- `AiClientRouter` 类注释中「本轮只交付路由与工厂，调用点暂不切」的说明删除。
- 确认 `UserAiClient.stream` 与 `SpringAiClient.stream` 行为一致（面试出题走流式）。

**入口前置校验（防异步任务中途静默失败）**：
- `AiClientRouter` 新增 `requireConfigured(Long userId)`：mock 模式直接放行；否则本人有默认配置或应用级 Key 已配置则放行；都没有 → 抛业务异常，经 `ApiExceptionHandler` 返回明确 ProblemDetail（提示「请先在个人中心接入模型」）。
- 在同步入口调用：简历 AI 解析（startParse）、创建面试、计划重试（retryPlan）、**开始面试（start，requireActive 之后、置 processing 之前）**、报告补建/重试。异步 Job 内部不重复校验（入口已拦），但失败信息仍按现有失败路径落库。
- 面试中途（submitAnswer/hint/skip）不加守卫：中途删配置属极端场景，走现有失败兜底。
- **测试策略（用户已确认）**：开发期只做编译自检，新增测试用例与全量测试统一延后到功能开发完成后（第 5 部分）补齐执行。

**验收**：三个 AgentService 不再直接注入应用级 `AiClient`；配置了个人默认模型的用户，其简历解析/面试/报告的 `model_call` 记录 provider/model 为其个人配置；无任何配置且无应用级 Key 时，三个入口返回明确引导提示而不是中途报错；mock 模式行为不变。

**约束文档**：修改 `.ai/constraints.md` §3：应用级 Key 只走环境变量；用户级 Key AES-GCM 加密入库、不回显、不进日志。

### 1.1.3 前端（个人中心）

- `api/types.ts` 新增 `AiProviderConfig` 等类型；新增 `stores/aiProvider.ts`（列表/保存/删除/测试/设默认）。
- 预置目录常量放前端 `constants/aiProviders.ts`（code/名称/默认 baseUrl/首字母块配色），与服务端目录一致。
- `ProfileView.vue` 新增「模型接入」区块：卡片网格（未接入的预置供应商也展示，引导接入）+ 右上「添加模型」；弹窗表单（供应商下拉/BaseUrl/模型名/API Key）；卡片操作按钮与状态徽标按 1.1.0。样式沿用现有设计变量，不引入 UI 组件库。
- 删除配置需二次确认（沿用项目现有确认交互方式）。

### 1.1.4 测试与验收

单测：加密解密往返、错误主密钥解密失败、upsert 留空 Key 沿用旧值、is_active 全用户唯一、删除默认自动顺延、Key 不出现在任何 DTO 序列化结果、mock 模式路由优先、无配置回落应用级。

**验收**：卡片墙可展示预置+自定义；配置可增删改查、可测试、可设默认；Key 不回显不进日志；路由三级优先级正确；`.\mvnw.cmd -q compile` 通过；前端 `pnpm typecheck` 通过（本轮如单独交付前端则跑一次，否则并入第 5 部分统一跑）。

## 1.2 知识树表 + 内置 Java 后端种子

**新迁移** `V8__add_skill_tree.sql`：

```sql
CREATE TABLE IF NOT EXISTS skill_tree (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NULL COMMENT '空=内置/全局',
  direction VARCHAR(50) NOT NULL,
  level VARCHAR(20) NOT NULL,
  name VARCHAR(100) NOT NULL,
  schema_json JSON NOT NULL,
  source VARCHAR(20) NOT NULL COMMENT 'BUILTIN / AI_GENERATED / IMPORT',
  status VARCHAR(20) NOT NULL COMMENT 'GENERATING / DRAFT / ACTIVE / DISABLED',
  version INT UNSIGNED NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_skill_tree_user (user_id),
  CONSTRAINT fk_skill_tree_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS knowledge_node (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tree_id BIGINT UNSIGNED NOT NULL,
  parent_id BIGINT UNSIGNED NULL,
  code VARCHAR(100) NOT NULL,
  name VARCHAR(200) NOT NULL,
  aliases_json JSON NULL,
  node_type VARCHAR(20) NOT NULL COMMENT 'CATEGORY / LEAF',
  attrs_json JSON NULL,
  sort_order INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_knowledge_node_tree_code (tree_id, code),
  KEY idx_knowledge_node_parent (parent_id),
  CONSTRAINT fk_knowledge_node_tree FOREIGN KEY (tree_id) REFERENCES skill_tree(id) ON DELETE CASCADE,
  CONSTRAINT fk_knowledge_node_parent FOREIGN KEY (parent_id) REFERENCES knowledge_node(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

同步 `sql/init.sql`、`test-schema.sql`。

**内置种子**：写一条 `BUILTIN / ACTIVE / user_id=NULL` 的 Java 后端树。**种子数据（12 模块 × 6~10 知识点，含 code/name/aliases/attrs 要点与常见考法）为执行前置输入，执行前由计划层单独提供**；未提供前先以「Java 基础 / 集合 / 并发 / JVM / Spring / MySQL / Redis / 消息队列 / 分布式 / 计算机网络 / 操作系统 / 设计模式与系统设计」12 个 CATEGORY 节点占位，LEAF 待补齐后回填。

**验收**：迁移可执行；内置树可读取；code 树内唯一。

## 1.3 树的 CRUD / 生成接口

**改动**：新包 `skilltree/{domain,mapper,service,web}`。

- `GET /api/v1/skill-trees`：我的树列表 + 内置树（本人可见范围）。
- `POST /api/v1/skill-trees`：描述岗位（名称、级别、JD/描述）→ 异步生成（202 + 轮询），状态 `GENERATING`；模型输出字段定义 + 节点树。
- `GET /api/v1/skill-trees/{id}`：树详情（含 schema）。
- `PUT /api/v1/skill-trees/{id}`：编辑 DRAFT 节点。
- `POST /api/v1/skill-trees/{id}/confirm`：DRAFT → ACTIVE。

服务端校验：编码唯一、层级/节点数上限、叶子节点必须可被一道题考察、名称不重复；不合格不落草稿。生成的树归生成者个人；内置树 `user_id=NULL` 全局可见，不可编辑。

**验收**：内置树可读；生成的树走 `GENERATING → DRAFT → ACTIVE`；归属校验正确。

---

# 2. 面试层（依赖地基 1.2）

> 目标：评估产出逐点命中（不依赖树），并把计划生成接到知识节点上（依赖树）。

## 2.1 评估输出结构加 rubricHits

**文件**：`src/main/java/com/deepinterview/interview/ai/TurnEvaluationDraft.java`

当前是 record：`score / suggestedAction / suggestedDirection / signals / evidence / conduct`。

**改为**：新增内层 record 与字段。

```java
public record TurnEvaluationDraft(
        Integer score,
        String suggestedAction,
        String suggestedDirection,
        Signals signals,
        List<Evidence> evidence,
        Conduct conduct,
        List<RubricHit> rubricHits) {

    public TurnEvaluationDraft {
        evidence = evidence == null ? new ArrayList<>() : new ArrayList<>(evidence);
        rubricHits = rubricHits == null ? new ArrayList<>() : new ArrayList<>(rubricHits);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RubricHit(String point, Boolean hit, String quote) {
    }

    // Signals / Evidence / Conduct 保持不变
}
```

**验收**：`rubricHits` 缺失时反序列化为空列表，不抛异常。

## 2.2 评估 Prompt 升 v2

**文件**：`src/main/java/com/deepinterview/interview/service/InterviewPrompts.java`

- `EVALUATION_VERSION` 由 `interview.eval.v1` → `interview.eval.v2`。
- `evaluationSystem()` 的 JSON 结构增加：

```
"rubricHits": [
  { "point": "核心评分点1的原文", "hit": true,  "quote": "本轮回答原话子串" },
  { "point": "核心评分点2的原文", "hit": false, "quote": null }
]
```

并加规则（写进 system 文本）：① 必须覆盖 `rubric.corePoints` 每一条；② point 逐字来自 corePoints；③ hit=true 必给 quote，hit=false 的 quote 为 null；④ hit 只按本轮回答判断。

**验收**：Prompt 明确含上述四条规则。

## 2.3 Mock 评估补 rubricHits

**文件**：`src/main/java/com/deepinterview/ai/MockAiClient.java`

`evaluationJson(String userPrompt)` 从 `<eval_context>` 的 `rubric.corePoints` 读评分点。**改为**构造 `rubricHits` 并加入返回 JSON：默认第一条 `hit=true, quote=answer 前 500 字`、其余 `hit=false`；answer 含「不会」或「跑题」→ 全部 `hit=false`；含「不完整」或「追问」→ 第一条 `hit=true` 其余 `hit=false`；corePoints 为空 → 空数组。

**验收**：Mock 评估 JSON 能被解析且含 rubricHits。

## 2.4 评估结果写 hit / missed 两列

**文件**：`src/main/java/com/deepinterview/interview/service/InterviewService.java`

在 `processAnswer` 中，`filterValidEvidence` 之后、构造 `EvaluationState` 之前调用新增方法，构造后写入：

```java
Map<String, List<String>> rubric = splitRubricHits(item, draft, answer);
evaluation.hitPointsJson = writeJson(rubric.get("hit"));
evaluation.missedPointsJson = writeJson(rubric.get("missed"));
```

新增私有方法 `splitRubricHits(PlanItemState item, TurnEvaluationDraft draft, TurnState answer)`：
1. `corePoints = item.rubric.corePoints()`，trim 去重作白名单；
2. 遍历 `draft.rubricHits()`：point 非空且精确等于某 corePoints 才合法；hit=true 且 quote 非空时，quote 必须按现有 `normalizeText` 子串匹配到 `answer.content`，否则该条命中无效；
3. `hit` = 合法且 hit=true 的 point；`missed` = corePoints 中不在 hit 里的点（用 corePoints 补齐漏报）；
4. rubricHits 缺失或全非法时，hit 空、missed 为全部 corePoints，**不失败整次评估**。

**注意**：`EvaluationState` 与 `turn_evaluation` 表已有 `hitPointsJson / missedPointsJson`，**不加列**。

**验收**：归档后 `turn_evaluation.hit_points_json / missed_points_json` 有合法 JSON 数组；漏报点进 missed。

## 2.5 面试选树 + 计划生成绑定节点

**新迁移（续 V8）**：

```sql
ALTER TABLE interview_session ADD COLUMN skill_tree_id BIGINT UNSIGNED NULL AFTER resume_id;
ALTER TABLE interview_plan_item ADD COLUMN knowledge_node_id BIGINT UNSIGNED NULL AFTER knowledge_point;
```

同步 `sql/init.sql`、`test-schema.sql`。

**改动**：
- `InterviewState` 加 `skillTreeId`；`PlanItemState` 加 `knowledgeNodeId`；创建面试时校验所选树 ACTIVE 且本人可见，写入 `skillTreeId`。
- `InterviewArchiveService.archive`：归档写 `skill_tree_id`；plan item 归档写 `knowledge_node_id`。
- `InterviewPrompts.planSystem`：module 约束由硬编码 5 个改为「从当前树读模块编码 + 别名」；要求输出 `knowledgePointCode`；`PLAN_VERSION` 升 `interview.plan.v2`。
- **候选池（不给整棵树）**：`InterviewPlanJob.generate` 调用模型前，服务端先按题型配比 + 难度 + 模块覆盖从树筛出候选 LEAF 节点池（约需题量的 2~3 倍），只把候选池的**精简视图**（code / name / module / 核心要点 / 常见考法，不含 aliases 与复习内容）放进 `plan_input`；模型从池内选题并输出 `knowledgePointCode`；`InterviewPlanValidator` 校验 code 在候选池白名单内，再转 `knowledge_node_id` 落库。完整版（掌握度就绪后）候选池按掌握度分布加权筛选（见 4.1）。
- `InterviewPlanValidator`：`normalizeBasicModule` 改为按树匹配；校验 `knowledgePointCode` 在树内（不在则置空，不因它失败整份计划）；写 `knowledge_node_id`。
- `evalContextJson`：增加 `map.put("knowledgeNodeId", item.knowledgeNodeId)`，让评估器拿到稳定归属（**输入，不是评估器输出**）。评估器输出保持 `rubricHits: [{point, hit, quote}]`，其中 point 是评分点原文，**不是知识点名称**。
- 主问题与追问共用同一 `knowledge_node_id`。

**验收**：创建面试需选 ACTIVE 树；计划项带 `knowledge_node_id`；无树时回退现有白名单逻辑（兼容）。

## 2.6 面试层测试

- rubricHits 拆分：非法 point 过滤、漏报补齐、hit quote 校验失败不算命中；
- 评估归档后 hit/missed 有值；
- 计划绑定：knowledgePointCode 合法则写 knowledge_node_id，非法则置空不失败计划。

**完成标准**：`.\mvnw.cmd -q compile` 通过；静态自查通过。

---

# 3. 报告层（依赖面试层 2.1~2.4）

> 目标：报告从「逐题重读对话」改为「聚合评估 + 批量表达」，并在报告成功后产出掌握度。

## 3.1 新增 EvaluationAggregator

**新文件**：`src/main/java/com/deepinterview/report/service/EvaluationAggregator.java`

纯 Java，无模型调用。产出类型：

```java
public record AggregatedQuestion(
        int planItemSeq,
        String module,
        String knowledgePoint,
        String questionIntent,
        String questionText,
        List<String> corePoints,
        List<String> hitPoints,
        List<String> missedPoints,
        Integer score,          // 各轮评估分平均后取整 1~5；无评估为 null
        boolean dontKnow,
        boolean offTopic,
        boolean answered,
        List<ReportEvidence> evidence) { }
```

聚合规则（输入 `planItems / turns / evaluations / corePoints`）：
1. 复用 `ReportSourceView.buildQuestions` 得每题 `QuestionView`；
2. 按 `planItemId` 分组 `TurnEvaluationRecord`；
3. `hitPoints`：解析各评估 `hitPointsJson` 合并去重，只保留在 corePoints 内；
4. `missedPoints`：corePoints 中不在 hitPoints 里的点；
5. `evidence`：解析各评估 `evidenceJson` 合并去重，quote 必须匹配 `ReportGenerator.candidateAnswers(turns)` 对应轮次原文（空白归一化子串），否则丢弃；
6. `score`：各评估 score 平均四舍五入取整，clamp 1~5；
7. `dontKnow/offTopic`：解析 `signalsJson`，任一 true 即 true；
8. `answered`：`QuestionView.answered()`。

**验收**：单测覆盖命中合并、漏报补齐、非法 evidence 丢弃、score 平均。

## 3.2 批量表达输出结构 + Prompt

**新文件**：`src/main/java/com/deepinterview/report/ai/QuestionBatchDraft.java`

```java
@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionBatchDraft(List<QuestionItemDraft> items) {
    public QuestionBatchDraft {
        items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QuestionItemDraft(
            Integer planItemSeq,
            String answerSummary,
            List<String> strengths,
            List<String> gaps,
            List<String> logicIssues,
            String improvement) {
        public QuestionItemDraft {
            strengths = strengths == null ? new ArrayList<>() : new ArrayList<>(strengths);
            gaps = gaps == null ? new ArrayList<>() : new ArrayList<>(gaps);
            logicIssues = logicIssues == null ? new ArrayList<>() : new ArrayList<>(logicIssues);
        }
    }
}
```

**文件**：`src/main/java/com/deepinterview/report/ai/ReportPrompts.java`

- 新增 `QUESTION_BATCH_VERSION = "report.question-batch.v1"`、`questionBatchSystem()`、`questionBatchUser(String batchJson)`。
- 内容：一次给整场逐题结构化事实，要求输出 `{items:[...]}`；每条 `planItemSeq` 与输入一一对应；只基于给定事实写 strengths/gaps/logicIssues/improvement，不补写候选人没说过的内容；禁止招聘判断与总分。
- 现有 `QUESTION_VERSION / SUMMARY_VERSION / questionSystem / summarySystem` 保留不动。

**验收**：新 Prompt 自洽；planItemSeq 一一对应；无录用类表述。

## 3.3 ReportGenerator 加批量方法

**文件**：`src/main/java/com/deepinterview/report/service/ReportGenerator.java`

新增 `analyzeQuestionsBatch(Long userId, Long sessionId, List<AggregatedQuestion> questions)`：
1. 组装 batchJson（每题 seq / module / knowledgePoint / questionIntent / corePoints / hitPoints / missedPoints / score / dontKnow / offTopic / 简短 evidence quotes）；
2. `agentService.complete(..., QUESTION_BATCH_VERSION, questionBatchSystem(), questionBatchUser(batchJson))`；
3. `ReportJson.extractJson` → `QuestionBatchDraft`；
4. 按 `planItemSeq` 组装 `List<PerQuestionAnalysis>`：文字字段取模型输出；`evidence` 取聚合事实（不信任模型）；`answered=true`；`question` 取 questionText（空则 knowledgePoint）；
5. 模型漏题：`gaps=missedPoints` 回填，不整体失败；多出计划外 seq：丢弃。

现有 `analyzeQuestion / summarize` 不动。

**验收**：批量输出转成与逐题路径同结构，evidence 来自聚合事实。

## 3.4 ReportJobRunner 加聚合分支

**文件**：`src/main/java/com/deepinterview/report/service/ReportJobRunner.java`

`run(Long sessionId)` 读 `planItems / turns` 后增加：
1. 读 `archiveService.evaluations(sessionId)`；
2. **判断走聚合**：evaluations 非空且**全部** `schemaVersion` 为 `interview.eval.v2`；否则走现有逐题路径（不动）；
3. 聚合路径：`EvaluationAggregator.aggregate(...)` → 过滤 `answered==false` → step key 固定 `"question-batch"`（先读缓存复用，否则 `analyzeQuestionsBatch`，成功写 SUCCEEDED，失败写 FAILED 并重试 1 次，仍失败 `failJob`）→ `savePartial` → 复用现有 `summarize / saveReport`。

**验收**：v2 评估走 `question-batch`；v1 走 `question:{seq}`；不双写。

## 3.5 报告事件 + 掌握度 + 复习接口

**新迁移（续 V8）**：

```sql
CREATE TABLE IF NOT EXISTS report_knowledge_assessment (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  report_id BIGINT UNSIGNED NOT NULL,
  session_id BIGINT UNSIGNED NOT NULL,
  plan_item_id BIGINT UNSIGNED NOT NULL,
  knowledge_node_id BIGINT UNSIGNED NOT NULL,
  outcome VARCHAR(20) NOT NULL COMMENT 'STRONG_PASS / PASS / PARTIAL / FAIL / UNASSESSED',
  difficulty TINYINT UNSIGNED NULL,
  followup_count TINYINT UNSIGNED NOT NULL DEFAULT 0,
  hint_used TINYINT NOT NULL DEFAULT 0,
  rubric_hit_rate DECIMAL(5,4) NULL,
  gaps_json JSON NULL,
  evidence_json JSON NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_ra_session (session_id),
  KEY idx_ra_node (knowledge_node_id),
  CONSTRAINT fk_ra_report FOREIGN KEY (report_id) REFERENCES report(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS user_knowledge_mastery (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  knowledge_node_id BIGINT UNSIGNED NOT NULL,
  level VARCHAR(20) NOT NULL COMMENT 'WEAK / NEEDS_PRACTICE / PRELIMINARY / MASTERED / UNKNOWN',
  evidence_count INT UNSIGNED NOT NULL DEFAULT 0,
  session_count INT UNSIGNED NOT NULL DEFAULT 0,
  last_session_id BIGINT UNSIGNED NULL,
  last_assessed_at DATETIME(3) NULL,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_mastery_user_node (user_id, knowledge_node_id),
  CONSTRAINT fk_mastery_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
  CONSTRAINT fk_mastery_node FOREIGN KEY (knowledge_node_id) REFERENCES knowledge_node(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

同步 `sql/init.sql`、`test-schema.sql`。

**改动**：
- `ReportJobRunner` 成功路径发布 `ReportGeneratedEvent`（事务提交后派发）。
- 新包 `review/{domain,mapper,service,web}`：
  - `KnowledgeAssessmentService`：由聚合事实 + `knowledge_node_id` 生成单场证据；未作答/跳过/提示 → `UNASSESSED`；区分 `session_count`（几场）与 `evidence_count`（几题）。
  - `MasteryService`：单场最多推「初步掌握」；「已掌握」需 ≥2 场独立正向证据；一次 FAIL 降一级但不把「已掌握」直接打薄弱；删除面试级联删证据并重算。
  - `ReviewController`：`GET /api/v1/review/overview?treeId=`、`GET /api/v1/review/nodes/{id}`。
- `ReportDtos` 详情增加 `knowledge` 数组。

**验收**：报告成功后产生证据与掌握度；归属校验；删除级联重算正确；`session_count` 与 `evidence_count` 口径正确（同一场多题只算一场）。

## 3.6 报告层测试

- `EvaluationAggregator`：命中合并、漏报补齐、非法 evidence 丢弃、score 平均；
- 报告聚合路径：v2 走 `question-batch`，v1 走旧路径；
- 掌握度：单场最多「初步掌握」、两场才「已掌握」、FAIL 降级、删除重算。

**完成标准**：`.\mvnw.cmd -q compile` 通过；静态自查通过。

---

# 4. 知识树收尾（依赖报告层 3.5）

## 4.1 抽题覆盖策略

**改动**：`InterviewPlanJob.generate` 组装计划输入时，增加「该用户在本树下的节点掌握度分布」，按桶给优先级（未考察最高、薄弱次之、待巩固居中、已掌握最低）；项目题按简历 `duties/achievements/followupCandidates` 轮换维度。

`InterviewPrompts.planSystem` 增加说明：优先覆盖未考察/薄弱节点，已掌握仅偶尔复测；不得破坏题型配比、难度、模块覆盖下限。

**验收**：计划输入含掌握度分布；硬约束仍由 `InterviewPlanValidator` 保证。

## 4.2 前端

- `api/types.ts` 集中新增类型；`stores/` 新增 review/skill-tree store。
- 报告详情 `ReportDetailView.vue` 加「知识掌握情况」区块。
- 新增「知识复习」页：模块卡片 → 节点详情，按 `schema_json` 动态渲染 `attrs_json`，主视图为覆盖度 + 风险（未考察、薄弱优先），每个节点显示掌握度、证据来源、跳回报告。
- 「模型接入」卡片墙已在 1.1.3 交付，此处不重复做。
- `InterviewListView.vue` 创建面试加选择技能树。
- `pnpm typecheck`（仅一次）。

---

# 5. 全量验证与提交

1. 后端 `.\mvnw.cmd test`（**全程一次**）；前端 `pnpm typecheck`（**一次**）。
2. 静态自查：重读改动、核对约束与引用一致性。
3. 更新 `docs/progress.md`、`docs/todo.md`、`.ai/project-index.md`；写 `.ai/sessions/session-summary-NN.md`。
4. 回复给出「改了什么 + 手动验证清单」，不得声称已做真实 MySQL/模型验证。

---

# 6. 用户手动验证清单

```powershell
cd D:\Code\DeepInterview
.\mvnw.cmd spring-boot:run
cd D:\Code\DeepInterview\frontend
pnpm dev
```

1. `AI_MODE=mock` 走完一场面试，报告正常生成（走 `question-batch` 步骤）。
2. 报告详情逐题分析、技术维度、优先改进项完整，证据可展开原话。
3. 真实模型跑一场：评估输出含 `rubricHits`，`turn_evaluation.hit_points_json / missed_points_json` 有数据。
4. 历史 v1 数据报告仍能生成（回退旧路径）。
5. 创建面试需选技能树；复习页显示模块覆盖度与薄弱/未考察清单，可跳回报告原话。
6. 个人中心「模型接入」：添加一个供应商（填 Base URL/模型/Key）→ 测试连接 → 设为默认 → 编辑留空 Key 保存后仍可测试通过 → 删除后默认自动顺延；任何响应与日志中看不到 Key 明文。
7. 个人模型接入后，生成的技能树走 `DRAFT → ACTIVE`，可用于创建面试（待知识树部分执行后验证）。
