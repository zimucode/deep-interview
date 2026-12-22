import { computed, ref } from "vue";
import { defineStore } from "pinia";

import { api, ApiError } from "@/api/http";
import type { ReportDetail, ReportSummary } from "@/api/types";

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

export const useReportStore = defineStore("reports", () => {
  const list = ref<ReportSummary[]>([]);
  const listLoading = ref(false);
  const current = ref<ReportDetail | null>(null);
  const detailLoading = ref(false);
  const retrying = ref(false);
  const errorMessage = ref("");

  /** 生成中的报告：列表页据此决定是否继续轮询。 */
  const hasGenerating = computed(() =>
    list.value.some((item) => item.status === "PENDING" || item.status === "GENERATING"),
  );

  function clearError(): void {
    errorMessage.value = "";
  }

  async function loadList(): Promise<void> {
    listLoading.value = true;
    try {
      list.value = await api.get<ReportSummary[]>("/reports");
    } catch (error) {
      errorMessage.value = messageOf(error, "加载报告列表失败");
    } finally {
      listLoading.value = false;
    }
  }

  async function loadOne(sessionId: number, silent = false): Promise<void> {
    if (!silent) {
      detailLoading.value = true;
      errorMessage.value = "";
    }
    try {
      current.value = await api.get<ReportDetail>(`/reports/${sessionId}`);
    } catch (error) {
      if (!silent) {
        errorMessage.value = messageOf(error, "加载报告失败");
        current.value = null;
      }
    } finally {
      if (!silent) {
        detailLoading.value = false;
      }
    }
  }

  /**
   * 报告生成失败后手动重试：复用同一条任务，不会产生第二份报告。
   */
  async function retry(sessionId: number): Promise<boolean> {
    if (retrying.value) {
      return false;
    }
    retrying.value = true;
    errorMessage.value = "";
    try {
      current.value = await api.post<ReportDetail>(`/reports/${sessionId}/retry`);
      await loadList();
      return true;
    } catch (error) {
      errorMessage.value = messageOf(error, "重试生成报告失败");
      return false;
    } finally {
      retrying.value = false;
    }
  }

  function isGenerating(status: ReportSummary["status"]): boolean {
    return status === "PENDING" || status === "GENERATING";
  }

  function isNotFound(error: unknown): boolean {
    return error instanceof ApiError && error.status === 404;
  }

  return {
    list,
    listLoading,
    current,
    detailLoading,
    retrying,
    errorMessage,
    hasGenerating,
    clearError,
    loadList,
    loadOne,
    retry,
    isGenerating,
    isNotFound,
  };
});
