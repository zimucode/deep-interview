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
