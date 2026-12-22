import type { ResumeSection } from "@/api/sections";

export interface CurrentUser {
  id: number;
  email: string;
  displayName: string | null;
  bio: string | null;
  avatarUrl: string | null;
  usingCustomAvatar: boolean;
}

export type ResumeStatus = "PARSING" | "DRAFT" | "READY" | "PARSE_FAILED";
export type ResumeSourceType = "PDF" | "DOCX" | "TEXT";

export interface ResumeSummary {
  id: number;
  name: string;
  status: ResumeStatus;
  sourceType: ResumeSourceType;
  fileId: number | null;
  hasRawText: boolean;
  editable: boolean;
  parseError: string | null;
  parentId: number | null;
  confirmedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ResumeAchievement {
  metric: string | null;
  evidence: string | null;
}

export interface ResumeProject {
  name: string | null;
  role: string | null;
  period: string | null;
  techStack: string[];
  duties: ResumeDuty[];
  achievements: ResumeAchievement[];
}

export interface ResumeDuty {
  title: string | null;
  detail: string | null;
}

export interface ResumeWorkExperience {
  company: string | null;
  position: string | null;
  startDate: string | null;
  endDate: string | null;
  type: "FULL_TIME" | "INTERNSHIP" | string;
  description: string | null;
}

export interface ResumeEducation {
  school: string | null;
  degree: string | null;
  major: string | null;
  period: string | null;
}

export interface ResumeFollowupCandidate {
  statement: string | null;
  reason: string | null;
}

export interface ResumeCertificate {
  name: string | null;
  date: string | null;
  description: string | null;
}

export interface ResumeContent {
  schemaVersion: string;
  name: string | null;
  phone: string | null;
  email: string | null;
  birthDate: string | null;
  location: string | null;
  educations: ResumeEducation[];
  workExperiences: ResumeWorkExperience[];
  projects: ResumeProject[];
  skills: string[];
  certificates: ResumeCertificate[];
  summary: string | null;
  followupCandidates: ResumeFollowupCandidate[];
}

export interface ResumeDetail extends ResumeSummary {
  rawText: string | null;
  draft: ResumeContent;
  confirmed: ResumeContent;
  sections: ResumeSection[];
}

export interface ResumeQuota {
  used: number;
  limit: number;
}

export type InterviewStatus =
  | "CREATED"
  | "PLAN_READY"
  | "PLAN_FAILED"
  | "IN_PROGRESS"
  | "FINISHED"
  | "ABORTED"
  | string;

export interface InterviewOption {
  value: string;
  label: string;
}

export interface InterviewDifficultyMix {
  basic: number;
  project: number;
  scenario: number;
  concurrency: number;
}

export interface InterviewDifficultyOption extends InterviewOption {
  questionCount: number;
  difficultyBase: number;
  mix: InterviewDifficultyMix;
}

export interface InterviewOptions {
  directions: InterviewOption[];
  difficulties: InterviewDifficultyOption[];
}

export interface InterviewBudget {
  mainQuestions: number;
  maxFollowupsPerQuestion: number;
  maxModelCalls: number;
  maxTokens: number;
}

export interface InterviewSummary {
  id: number;
  direction: string;
  difficulty: string;
  difficultyLabel: string;
  questionCount: number;
  status: InterviewStatus;
  phase: string | null;
  resumeName: string | null;
  createdAt: string;
  startedAt: string | null;
  endedAt: string | null;
  elapsedSeconds: number | null;
  endReason: string | null;
  active: boolean;
}

export interface InterviewPlanItemOverview {
  seq: number;
  module: string;
  knowledgePoint: string;
  phase: string;
  sourceType: string;
  sourceRef: string | null;
  expectedSeconds: number;
  maxFollowups: number;
  allowFollowUp: boolean;
}

export interface InterviewProgress {
  mainAsked: number;
  mainTotal: number;
  followupsUsed: number;
  hintUsed: number;
  currentItemSeq: number | null;
  currentItemHintUsed: number;
  currentItemFollowupsUsed: number;
}

export interface InterviewTurn {
  id: number | null;
  seq: number;
  planItemSeq: number | null;
  role: string;
  turnType: string;
  content: string | null;
  createdAt: string;
  followupDirection: string | null;
}

/**
 * 前端乐观展示的“我的回答”。
 * 发送即上屏，后端确认落库后由服务端 turns 接管；failed 表示评估失败，可按同一 clientMessageId 重试。
 */
export interface InterviewLocalTurn {
  clientMessageId: string;
  interviewId: number;
  content: string;
  createdAt: string;
  state: "sending" | "failed" | "done";
  /** 发送前服务端已有多少条 CANDIDATE 轮次，用于把本地气泡精确对齐到服务端轮次。 */
  candidateBaseline: number;
}

/** 聊天区统一渲染用的气泡模型（服务端 turns + 本地乐观气泡合并结果）。 */
export interface InterviewChatTurn {
  key: string;
  role: string;
  turnType: string;
  content: string;
  createdAt: string;
  followupDirection: string | null;
  /** 已发出但服务端尚未确认落库。 */
  pending: boolean;
  /** 评估失败，需要用户点击重试。 */
  failed: boolean;
  clientMessageId: string | null;
}

export interface InterviewDetail {
  id: number;
  direction: string;
  difficulty: string;
  difficultyLabel: string;
  status: InterviewStatus;
  phase: string | null;
  resumeId: number | null;
  resumeName: string | null;
  questionCount: number;
  createdAt: string;
  startedAt: string | null;
  endedAt: string | null;
  elapsedSeconds: number | null;
  endReason: string | null;
  budget: InterviewBudget | null;
  planOverview: InterviewPlanItemOverview[];
  progress: InterviewProgress;
  turns: InterviewTurn[];
  busy: boolean;
}

/** 报告状态：与面试主状态机相互独立。 */
export type ReportStatus = "PENDING" | "GENERATING" | "SUCCEEDED" | "FAILED" | string;

export interface ReportSummary {
  sessionId: number;
  direction: string;
  difficulty: string;
  resumeName: string | null;
  startedAt: string | null;
  endedAt: string | null;
  elapsedSeconds: number | null;
  endReason: string | null;
  /** 报告状态；为 null 表示还没有报告记录。 */
  status: ReportStatus | null;
  completenessNote: string | null;
  generatedAt: string | null;
  /** 是否可以手动重试（生成失败时）。 */
  retryable: boolean;
}

export interface ReportEvidence {
  turnSeq: number;
  quote: string;
}

export interface ReportTechnicalDimension {
  dimension: string;
  /** 1~5 分；证据不足时为 null（显示“暂无法判断”）。 */
  score: number | null;
  description: string;
  evidence: ReportEvidence[];
}

export interface ReportSoftSkillObservation {
  dimension: string;
  observation: string;
  evidence: ReportEvidence[];
}

export interface ReportPerQuestion {
  planItemSeq: number;
  question: string;
  answerSummary: string;
  strengths: string[];
  gaps: string[];
  logicIssues: string[];
  improvement: string | null;
  evidence: ReportEvidence[];
  answered: boolean;
}

export interface ReportImprovement {
  title: string;
  suggestion: string;
}

export interface ReportContent {
  summary: string | null;
  technical: ReportTechnicalDimension[];
  softSkills: ReportSoftSkillObservation[];
  perQuestion: ReportPerQuestion[];
  improvements: ReportImprovement[];
}

export interface ReportDetail {
  sessionId: number;
  direction: string;
  difficulty: string;
  resumeName: string | null;
  startedAt: string | null;
  endedAt: string | null;
  elapsedSeconds: number | null;
  endReason: string | null;
  status: ReportStatus;
  errorMessage: string | null;
  completenessNote: string | null;
  generatedAt: string | null;
  modelName: string | null;
  promptVersion: string | null;
  content: ReportContent;
  /** 绑定了知识节点的逐题知识证据；未绑树时为空数组。 */
  knowledge: ReportKnowledgeItem[];
}

/** 报告详情中的单题知识证据。 */
export interface ReportKnowledgeItem {
  planItemSeq: number | null;
  knowledgeNodeId: number;
  nodeCode: string;
  nodeName: string;
  outcome: string;
  difficulty: number | null;
  followupCount: number;
  hintUsed: boolean;
  rubricHitRate: number | null;
  gaps: string[];
  evidence: ReportEvidence[];
}

export type AiProviderStatus = "UNVERIFIED" | "CONNECTED" | "FAILED";

export interface AiProviderConfig {
  provider: string;
  baseUrl: string;
  model: string;
  status: AiProviderStatus;
  isActive: boolean;
  lastTestedAt: string | null;
  hasKey: boolean;
}

export interface AiProviderUpsertPayload {
  baseUrl: string;
  model: string;
  apiKey: string;
}

export interface AiProviderTestResult {
  success: boolean;
  message: string;
  provider: AiProviderConfig;
}

export interface AiProviderTestOutcome {
  success: boolean;
  message: string;
}

export interface SkillTreeSummary {
  id: number;
  name: string;
  direction: string;
  level: string;
  source: string;
  status: string;
  moduleCount: number;
  leafCount: number;
}

export interface KnowledgeNodeView {
  id: number;
  code: string;
  name: string;
  aliases: string[];
  attrs: Record<string, unknown>;
}

export interface KnowledgeModuleView {
  id: number;
  code: string;
  name: string;
  nodes: KnowledgeNodeView[];
}

export interface SkillTreeAttrField {
  key: string;
  label: string;
  type: string;
}

export interface SkillTreeDetail {
  id: number;
  name: string;
  direction: string;
  level: string;
  source: string;
  status: string;
  schema: { attrFields?: SkillTreeAttrField[] };
  modules: KnowledgeModuleView[];
}

/** 掌握度等级：未考察 / 薄弱 / 待巩固 / 初步掌握 / 已掌握。 */
export type MasteryLevel = "UNKNOWN" | "WEAK" | "NEEDS_PRACTICE" | "PRELIMINARY" | "MASTERED";

export interface ReviewNodeBrief {
  nodeId: number;
  code: string;
  name: string;
  level: MasteryLevel | string;
  sessionCount: number;
  evidenceCount: number;
  lastSessionId: number | null;
}

export interface ReviewModuleOverview {
  categoryId: number;
  code: string;
  name: string;
  total: number;
  assessed: number;
  mastered: number;
  weak: number;
  unassessed: number;
  nodes: ReviewNodeBrief[];
}

export interface ReviewOverview {
  treeId: number | null;
  treeName: string | null;
  direction: string | null;
  modules: ReviewModuleOverview[];
  /** 风险清单：未考察 → 薄弱 → 待巩固 优先。 */
  riskNodes: ReviewNodeBrief[];
}

export interface ReviewMastery {
  level: MasteryLevel | string;
  sessionCount: number;
  evidenceCount: number;
  lastSessionId: number | null;
  lastAssessedAt: string | null;
}

/** 节点证据来源：可跳回对应报告。 */
export interface ReviewSource {
  sessionId: number;
  reportId: number | null;
  planItemSeq: number | null;
  outcome: string;
  rubricHitRate: number | null;
  gaps: string[];
  evidence: ReportEvidence[];
  createdAt: string | null;
}

export interface ReviewNodeDetail {
  nodeId: number;
  treeId: number;
  code: string;
  name: string;
  nodeType: string;
  attrs: Record<string, unknown>;
  mastery: ReviewMastery;
  sources: ReviewSource[];
}
