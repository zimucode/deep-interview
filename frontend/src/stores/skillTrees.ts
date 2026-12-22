import { ref } from "vue";
import { defineStore } from "pinia";

import { api } from "@/api/http";
import type { SkillTreeDetail, SkillTreeSummary } from "@/api/types";

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

export const useSkillTreeStore = defineStore("skillTrees", () => {
  const trees = ref<SkillTreeSummary[]>([]);
  const listLoading = ref(false);
  const current = ref<SkillTreeDetail | null>(null);
  const detailLoading = ref(false);
  const errorMessage = ref("");

  async function loadList(): Promise<void> {
    listLoading.value = true;
    try {
      trees.value = await api.get<SkillTreeSummary[]>("/skill-trees");
    } catch (error) {
      errorMessage.value = messageOf(error, "加载知识树列表失败");
    } finally {
      listLoading.value = false;
    }
  }

  async function loadDetail(treeId: number): Promise<void> {
    detailLoading.value = true;
    errorMessage.value = "";
    try {
      current.value = await api.get<SkillTreeDetail>(`/skill-trees/${treeId}`);
    } catch (error) {
      errorMessage.value = messageOf(error, "加载知识树失败");
      current.value = null;
    } finally {
      detailLoading.value = false;
    }
  }

  return { trees, listLoading, current, detailLoading, errorMessage, loadList, loadDetail };
});
