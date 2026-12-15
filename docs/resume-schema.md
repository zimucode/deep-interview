# 简历统一输出结构（resume.v4）

简历解析（AI 与规则预填）统一输出下面这一份 JSON。字段固定，字段名不再随意变化；前端表单与 `resume.draft_json` / `confirmed_json` 存的就是它。

## 字段定义

| 顶层字段 | 类型 | 说明 |
|---|---|---|
| `schemaVersion` | string | 固定 `"resume.v4"` |
| `name` | string | 姓名 |
| `phone` | string | 手机号 |
| `email` | string | 邮箱 |
| `birthDate` | string | 出生日期，`YYYY-MM-DD` 或 `YYYY-MM`，没有为空字符串 |
| `location` | string | 居住地 |
| `educations` | array | 教育经历，见下表 |
| `workExperiences` | array | 工作 / 实习经历，见下表 |
| `projects` | array | 项目经历，见下表 |
| `skills` | string[] | 技能 / 技术名词 |
| `certificates` | array | 证书、获奖、荣誉，见下表 |
| `summary` | string | 个人概要（辅助字段） |
| `followupCandidates` | array | 可能被追问的表述（辅助字段，供面试计划用） |

### educations[]：教育经历

| 字段 | 说明 |
|---|---|
| `school` | 学校 |
| `major` | 专业 |
| `period` | 时间（如 `2023.09-2027.06`） |
| `degree` | 学历（如 本科 / 硕士） |

### workExperiences[]：工作 / 实习经历

| 字段 | 说明 |
|---|---|
| `company` | 公司 |
| `position` | 岗位 |
| `startDate` | 开始时间 `YYYY-MM`，缺失为空字符串 |
| `endDate` | 结束时间 `YYYY-MM`；`至今` 写「至今」 |
| `type` | `FULL_TIME`（正式工作）或 `INTERNSHIP`（实习） |
| `description` | 描述：这段工作或实习做了什么，多条用换行分隔 |

实习不单独归类，统一放在 `workExperiences`，用 `type = "INTERNSHIP"` 区分。

### projects[]：项目经历

| 字段 | 说明 |
|---|---|
| `name` | 项目名称 |
| `role` | 角色 / 岗位 |
| `period` | 时间 |
| `techStack` | 技术栈，string[] |
| `duties` | 个人职责，对象数组：`{title, detail}` |
| `achievements` | 量化成果数组：`{metric, evidence}` |

`duties` 的每一项固定为 `{title, detail}`：`title` 用 4–8 个字概括一个职责方面（如「架构设计」「性能调优」「分表设计」）；`detail` 用一个句子写清动作、方法和结果，不重复标题，量化数字放在 `achievements` 里。

`evidence` 必须是简历原文的连续片段，由后端校验；原文里找不到的会自动丢弃，避免模型编造。

### certificates[]：证书与奖项

| 字段 | 说明 |
|---|---|
| `name` | 证书 / 奖项名称 |
| `date` | 获得时间 |
| `description` | 等级、颁发机构等补充说明 |

### followupCandidates[]：可能被追问的表述

| 字段 | 说明 |
|---|---|
| `statement` | 简历中的表述 |
| `reason` | 可能被追问的风险原因 |

## 示例

```json
{
  "schemaVersion": "resume.v4",
  "name": "何文斌",
  "phone": "19859621183",
  "email": "2949612637@qq.com",
  "birthDate": "2004-03",
  "location": "福建厦门",
  "educations": [
    {
      "school": "厦门理工学院",
      "major": "软件工程",
      "period": "2023.09-2027.06",
      "degree": "本科"
    }
  ],
  "workExperiences": [
    {
      "company": "某某科技有限公司",
      "position": "Java 后端开发实习生",
      "startDate": "2024-07",
      "endDate": "2024-09",
      "type": "INTERNSHIP",
      "description": "参与订单接口开发与性能优化"
    }
  ],
  "projects": [
    {
      "name": "Asyncflow 异步任务处理框架",
      "role": "后端负责人",
      "period": "2024.02-2024.04",
      "techStack": ["Spring Boot", "Redis", "MySQL"],
      "duties": [
        {
          "title": "架构设计",
          "detail": "将框架拆分为 flowsvr、worker 与任务治理三个模块：flowsvr 对接任务数据库并提供任务接口，worker 竞争分布式锁后拉取任务，任务治理模块负责任务状态管理。"
        },
        {
          "title": "任务调度",
          "detail": "实现任务自动获取、失败重试与任务状态流转。"
        }
      ],
      "achievements": [
        {"metric": "性能从 500QPS 提升到 2000QPS", "evidence": "性能从开始的500QPS提升到2000QPS"}
      ]
    }
  ],
  "skills": ["Java", "Spring Boot", "MySQL", "Redis"],
  "certificates": [
    {"name": "第十五届蓝桥杯软件赛省赛", "date": "2024年", "description": "省二"}
  ],
  "summary": "计算机相关专业在读，方向为 Java 后端开发。",
  "followupCandidates": [
    {"statement": "性能提升到 2000QPS", "reason": "缺少压测环境、并发量等口径说明"}
  ]
}
```

## 解析流程与约束

1. **先做版面还原**：PDF 提取带坐标/字号/加粗的视觉行 → 按页识别栏（双栏按栏读，不交错）→ 同一行左右片段合并（如「学校 + 就读时间」）→ 识别章节标题；
   支持跨页章节（第 2 页不会把上一页的项目截断）。
2. **规则预填**（确定性，无模型）：从抬头提取姓名/手机号/邮箱/出生日期/居住地，按章节映射教育、工作/实习、项目、技能、证书；不准确处用户可改。
3. **AI 解析**（可选手动触发）：把已切好的章节交给模型，按本结构输出 JSON；模型输出经 JSON 解析与 `hasContent` 校验，`achievements[].evidence` 必须在原文中找到；解析失败时保留规则预填结果。
4. 模型输出以 `schemaVersion` + `ResumeParsePrompt.PROMPT_VERSION`（当前 `resume.parse.v4`）记录在 `model_call` 中。
5. 用户必须确认后才能成为 `READY` 版本；`READY` 版本也可以直接修改，保存后同步更新结构化的“当前内容/已确认内容”并保持可用。如需保留原内容，可基于它复制新版本。
6. 每个普通用户最多保存 10 份简历（含所有状态和复制的新版本）；AI 重新解析 `READY` 版本会回到 `DRAFT`，需要重新确认。

## 关于旧数据

`resume.v1` / `resume.v2` / `resume.v3` 的已确认版本不会被自动改写结构；重新上传、重新解析或复制新版本后会按 `resume.v4` 输出。后端读取旧草稿时会补齐缺失数组，不会报错。

旧版 `projects[].duties` 是字符串数组（如 `"架构设计：将框架拆分为……"`），读取时会自动按第一个冒号拆成 `{title, detail}`；没有冒号的整句放入 `detail`。新版本输出统一使用对象数组。
