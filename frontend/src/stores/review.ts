import { ref } from "vue";
import { defineStore } from "pinia";

import { api } from "@/api/http";
import type { ReviewNodeDetail, ReviewOverview } from "@/api/types";

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

export const useReviewStore = defineStore("review", () => {
  const overview = ref<ReviewOverview | null>(null);
  const overviewLoading = ref(false);
  const errorMessage = ref("");

  const nodeDetail = ref<ReviewNodeDetail | null>(null);
  const nodeLoading = ref(false);
  const nodeError = ref("");

  async function loadOverview(treeId?: number | null): Promise<void> {
    overviewLoading.value = true;
    errorMessage.value = "";
    try {
      const query = treeId ? `?treeId=${treeId}` : "";
      overview.value = await api.get<ReviewOverview>(`/review/overview${query}`);
    } catch (error) {
      errorMessage.value = messageOf(error, "加载复习总览失败");
      overview.value = null;
    } finally {
      overviewLoading.value = false;
    }
  }

  async function loadNode(nodeId: number): Promise<void> {
    nodeLoading.value = true;
    nodeError.value = "";
    nodeDetail.value = null;
    try {
      nodeDetail.value = await api.get<ReviewNodeDetail>(`/review/nodes/${nodeId}`);
    } catch (error) {
      nodeError.value = messageOf(error, "加载节点详情失败");
    } finally {
      nodeLoading.value = false;
    }
  }

  function closeNode(): void {
    nodeDetail.value = null;
    nodeError.value = "";
  }

  return {
    overview,
    overviewLoading,
    errorMessage,
    nodeDetail,
    nodeLoading,
    nodeError,
    loadOverview,
    loadNode,
    closeNode,
  };
});