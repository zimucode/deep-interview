import type {
  ResumeCertificate,
  ResumeContent,
  ResumeDuty,
  ResumeEducation,
  ResumeProject,
  ResumeWorkExperience,
} from "@/api/types";

function mergeStrings(base: string[], incoming: string[]): string[] {
  const result = [...base];
  for (const value of incoming) {
    const trimmed = value?.trim();
    if (trimmed && !result.some((item) => item.trim() === trimmed)) {
      result.push(trimmed);
    }
  }
  return result;
}

function mergeDuties(base: ResumeDuty[], incoming: ResumeDuty[]): ResumeDuty[] {
  const result = [...base];
  for (const duty of incoming ?? []) {
    const same = result.some(
      (item) => (item.title ?? "") === (duty.title ?? "") && (item.detail ?? "") === (duty.detail ?? ""),
    );
    if (!same) {
      result.push({ title: duty.title ?? "", detail: duty.detail ?? "" });
    }
  }
  return result;
}

function mergeProjects(base: ResumeProject[], incoming: ResumeProject[]): ResumeProject[] {
  const result = [...base];
  for (const project of incoming) {
    const same = result.find((item) => item.name?.trim() && item.name.trim() === project.name?.trim());
    if (same) {
      same.techStack = mergeStrings(same.techStack ?? [], project.techStack ?? []);
      same.duties = mergeDuties(same.duties ?? [], project.duties ?? []);
      const existing = new Set((same.achievements ?? []).map((item) => item.metric ?? ""));
      for (const achievement of project.achievements ?? []) {
        if (!existing.has(achievement.metric ?? "")) {
          same.achievements = [...(same.achievements ?? []), achievement];
        }
      }
      continue;
    }
    result.push({
      ...project,
      techStack: [...(project.techStack ?? [])],
      duties: [...(project.duties ?? [])],
      achievements: [...(project.achievements ?? [])],
    });
  }
  return result;
}

function mergeWork(base: ResumeWorkExperience[], incoming: ResumeWorkExperience[]): ResumeWorkExperience[] {
  const result = [...base];
  for (const item of incoming ?? []) {
    const same = result.find(
      (existing) =>
        existing.company?.trim() === item.company?.trim() &&
        existing.position?.trim() === item.position?.trim() &&
        existing.startDate?.trim() === item.startDate?.trim() &&
        existing.type === item.type,
    );
    if (same) {
      if (!same.description?.trim()) {
        same.description = item.description;
      }
    } else {
      result.push({ ...item });
    }
  }
  return result;
}

function mergeEducations(base: ResumeEducation[], incoming: ResumeEducation[]): ResumeEducation[] {
  const result = [...base];
  for (const item of incoming ?? []) {
    const same = result.find(
      (existing) =>
        existing.school?.trim() === item.school?.trim() &&
        existing.major?.trim() === item.major?.trim() &&
        existing.period?.trim() === item.period?.trim(),
    );
    if (!same) {
      result.push({ ...item });
    }
  }
  return result;
}

function mergeCertificates(base: ResumeCertificate[], incoming: ResumeCertificate[]): ResumeCertificate[] {
  const result = [...base];
  for (const item of incoming ?? []) {
    const same = result.find(
      (existing) => existing.name?.trim() === item.name?.trim() && existing.date?.trim() === item.date?.trim(),
    );
    if (!same) {
      result.push({ ...item });
    }
  }
  return result;
}

/**
 * 把「章节预填」的结果合并进现有表单内容。
 *
 * 追加而不是覆盖：用户已经填过的内容不会被预填结果冲掉。
 */
export function mergeResumeContent(base: ResumeContent, incoming: ResumeContent): ResumeContent {
  return {
    schemaVersion: base.schemaVersion || incoming.schemaVersion,
    name: base.name?.trim() ? base.name : incoming.name,
    phone: base.phone?.trim() ? base.phone : incoming.phone,
    email: base.email?.trim() ? base.email : incoming.email,
    birthDate: base.birthDate?.trim() ? base.birthDate : incoming.birthDate,
    location: base.location?.trim() ? base.location : incoming.location,
    educations: mergeEducations(base.educations ?? [], incoming.educations ?? []),
    workExperiences: mergeWork(base.workExperiences ?? [], incoming.workExperiences ?? []),
    projects: mergeProjects(base.projects ?? [], incoming.projects ?? []),
    skills: mergeStrings(base.skills ?? [], incoming.skills ?? []),
    certificates: mergeCertificates(base.certificates ?? [], incoming.certificates ?? []),
    summary: base.summary?.trim() ? base.summary : incoming.summary,
    followupCandidates: mergeStrings(
      (base.followupCandidates ?? []).map((item) => item.statement ?? ""),
      (incoming.followupCandidates ?? []).map((item) => item.statement ?? ""),
    ).map((statement) => {
      const found = (incoming.followupCandidates ?? []).find((item) => item.statement === statement);
      return found ?? { statement, reason: null };
    }),
  };
}
