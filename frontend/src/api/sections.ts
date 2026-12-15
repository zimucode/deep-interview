export type SectionCategory =
  | "EDUCATION"
  | "WORK"
  | "INTERNSHIP"
  | "PROJECT"
  | "SKILL"
  | "SUMMARY"
  | "AWARD"
  | "CONTACT"
  | "OTHER";

export interface ResumeSection {
  index: number;
  heading: string | null;
  category: SectionCategory;
  columnIndex: number;
  text: string;
  lines: string[];
}

export const sectionCategoryText: Record<SectionCategory, string> = {
  EDUCATION: "教育背景",
  WORK: "工作经历",
  INTERNSHIP: "实习经历",
  PROJECT: "项目经历",
  SKILL: "专业技能",
  SUMMARY: "自我评价",
  AWARD: "获奖证书",
  CONTACT: "联系方式",
  OTHER: "其他",
};
