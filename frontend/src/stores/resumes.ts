import { computed, ref } from "vue";
import { defineStore } from "pinia";

import { api } from "@/api/http";
import type { ResumeContent, ResumeDetail, ResumeQuota, ResumeSummary } from "@/api/types";

export const useResumeStore = defineStore("resumes", () => {
  const resumes = ref<ResumeSummary[]>([]);
  const quota = ref<ResumeQuota | null>(null);
  const current = ref<ResumeDetail | null>(null);
  const loading = ref(false);
  const saving = ref(false);
  const errorMessage = ref("");

  const readyResumes = computed(() => resumes.value.filter((item) => item.status === "READY"));
  const atLimit = computed(() => quota.value !== null && quota.value.used >= quota.value.limit);

  async function load(): Promise<void> {
    loading.value = true;
    errorMessage.value = "";
    try {
      const [list, currentQuota] = await Promise.all([
        api.get<ResumeSummary[]>("/resumes"),
        api.get<ResumeQuota>("/resumes/quota"),
      ]);
      resumes.value = list;
      quota.value = currentQuota;
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "加载简历列表失败";
    } finally {
      loading.value = false;
    }
  }

  async function loadQuota(): Promise<void> {
    try {
      quota.value = await api.get<ResumeQuota>("/resumes/quota");
    } catch {
      // 配额读取失败不影响简历详情的查看与编辑，创建时后端仍会校验上限。
    }
  }

  async function loadOne(id: number): Promise<void> {
    loading.value = true;
    errorMessage.value = "";
    try {
      current.value = await api.get<ResumeDetail>(`/resumes/${id}`);
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "加载简历详情失败";
      current.value = null;
    } finally {
      loading.value = false;
    }
  }

  async function uploadFile(file: File, name?: string): Promise<ResumeDetail> {
    saving.value = true;
    errorMessage.value = "";
    try {
      const form = new FormData();
      form.append("file", file);
      // 名称作为表单字段传递，避免中文出现在 URL 里被服务端拒绝。
      if (name?.trim()) {
        form.append("name", name.trim());
      }
      const created = await api.upload<ResumeDetail>("/resumes", form);
      await load();
      return created;
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "上传简历失败";
      throw error;
    } finally {
      saving.value = false;
    }
  }

  async function createFromText(text: string, name?: string): Promise<ResumeDetail> {
    saving.value = true;
    errorMessage.value = "";
    try {
      const created = await api.post<ResumeDetail>("/resumes/text", {
        text,
        name: name?.trim() || undefined,
      });
      await load();
      return created;
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "创建简历失败";
      throw error;
    } finally {
      saving.value = false;
    }
  }

  async function saveDraft(id: number, name: string, content: ResumeContent): Promise<ResumeDetail> {
    saving.value = true;
    errorMessage.value = "";
    try {
      const updated = await api.put<ResumeDetail>(`/resumes/${id}/draft`, { name, content });
      current.value = updated;
      await load();
      return updated;
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "保存草稿失败";
      throw error;
    } finally {
      saving.value = false;
    }
  }

  async function confirm(id: number): Promise<ResumeDetail> {
    saving.value = true;
    errorMessage.value = "";
    try {
      const updated = await api.post<ResumeDetail>(`/resumes/${id}/confirm`);
      current.value = updated;
      await load();
      return updated;
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "确认保存失败";
      throw error;
    } finally {
      saving.value = false;
    }
  }

  async function createVersion(id: number, name?: string): Promise<ResumeDetail> {
    saving.value = true;
    errorMessage.value = "";
    try {
      const created = await api.post<ResumeDetail>(`/resumes/${id}/versions`, {
        name: name?.trim() || undefined,
      });
      await load();
      return created;
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "创建新版本失败";
      throw error;
    } finally {
      saving.value = false;
    }
  }

  async function prefillSection(id: number, sectionIndex: number): Promise<ResumeContent> {
    saving.value = true;
    errorMessage.value = "";
    try {
      return await api.post<ResumeContent>(`/resumes/${id}/prefill`, { sectionIndex });
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "章节预填失败";
      throw error;
    } finally {
      saving.value = false;
    }
  }

  async function startParse(id: number): Promise<ResumeDetail> {
    saving.value = true;
    errorMessage.value = "";
    try {
      const started = await api.post<ResumeDetail>(`/resumes/${id}/parse`);
      current.value = started;
      return started;
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "发起 AI 解析失败";
      throw error;
    } finally {
      saving.value = false;
    }
  }

  async function remove(id: number): Promise<void> {
    saving.value = true;
    errorMessage.value = "";
    try {
      await api.delete(`/resumes/${id}`);
      if (current.value?.id === id) {
        current.value = null;
      }
      await load();
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : "删除简历失败";
      throw error;
    } finally {
      saving.value = false;
    }
  }

  return {
    resumes,
    quota,
    current,
    loading,
    saving,
    errorMessage,
    readyResumes,
    atLimit,
    load,
    loadQuota,
    loadOne,
    uploadFile,
    createFromText,
    saveDraft,
    confirm,
    createVersion,
    prefillSection,
    startParse,
    remove,
  };
});
