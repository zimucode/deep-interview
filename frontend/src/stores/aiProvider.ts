import { computed, ref } from "vue";
import { defineStore } from "pinia";

import { api } from "@/api/http";
import type {
  AiProviderConfig,
  AiProviderTestOutcome,
  AiProviderTestResult,
  AiProviderUpsertPayload,
} from "@/api/types";
import { aiProviderName } from "@/constants/aiProviders";

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

export const useAiProviderStore = defineStore("aiProvider", () => {
  const list = ref<AiProviderConfig[]>([]);
  const loading = ref(false);
  const saving = ref(false);
  const busyProvider = ref<string | null>(null);
  const errorMessage = ref("");
  const noticeMessage = ref("");
  const testResults = ref<Record<string, AiProviderTestOutcome>>({});

  const defaultProvider = computed(() => list.value.find((item) => item.isActive) ?? null);

  function clearError(): void {
    errorMessage.value = "";
  }

  function clearNotice(): void {
    noticeMessage.value = "";
  }

  function configOf(provider: string): AiProviderConfig | undefined {
    return list.value.find((item) => item.provider === provider);
  }

  function replaceConfig(view: AiProviderConfig): void {
    if (list.value.some((item) => item.provider === view.provider)) {
      list.value = list.value.map((item) => (item.provider === view.provider ? view : item));
    } else {
      list.value = [...list.value, view];
    }
  }

  function clearTestResult(provider: string): void {
    if (!(provider in testResults.value)) {
      return;
    }
    const next = { ...testResults.value };
    delete next[provider];
    testResults.value = next;
  }

  async function load(): Promise<void> {
    loading.value = true;
    try {
      list.value = await api.get<AiProviderConfig[]>("/ai-providers");
    } catch (error) {
      errorMessage.value = messageOf(error, "加载模型接入配置失败");
    } finally {
      loading.value = false;
    }
  }

  /**
   * 新增或编辑配置。apiKey 传空串表示沿用已保存的 Key。
   */
  async function save(provider: string, payload: AiProviderUpsertPayload): Promise<boolean> {
    saving.value = true;
    errorMessage.value = "";
    noticeMessage.value = "";
    try {
      const saved = await api.put<AiProviderConfig>(`/ai-providers/${provider}`, payload);
      replaceConfig(saved);
      clearTestResult(provider);
      noticeMessage.value = `${aiProviderName(provider)} 配置已保存`;
      return true;
    } catch (error) {
      errorMessage.value = messageOf(error, "保存模型接入配置失败");
      return false;
    } finally {
      saving.value = false;
    }
  }

  async function remove(provider: string): Promise<boolean> {
    busyProvider.value = provider;
    errorMessage.value = "";
    noticeMessage.value = "";
    try {
      await api.delete<void>(`/ai-providers/${provider}`);
      await load();
      clearTestResult(provider);
      noticeMessage.value = `已删除 ${aiProviderName(provider)} 配置`;
      return true;
    } catch (error) {
      errorMessage.value = messageOf(error, "删除模型接入配置失败");
      return false;
    } finally {
      busyProvider.value = null;
    }
  }

  async function test(provider: string): Promise<boolean> {
    busyProvider.value = provider;
    errorMessage.value = "";
    noticeMessage.value = "";
    try {
      const result = await api.post<AiProviderTestResult>(`/ai-providers/${provider}/test`);
      replaceConfig(result.provider);
      testResults.value = {
        ...testResults.value,
        [provider]: { success: result.success, message: result.message },
      };
      if (result.success) {
        noticeMessage.value = `${aiProviderName(provider)} 连接成功`;
      } else {
        errorMessage.value = `${aiProviderName(provider)} ${result.message}`;
      }
      return result.success;
    } catch (error) {
      errorMessage.value = messageOf(error, "测试连接失败");
      return false;
    } finally {
      busyProvider.value = null;
    }
  }

  async function activate(provider: string): Promise<boolean> {
    busyProvider.value = provider;
    errorMessage.value = "";
    noticeMessage.value = "";
    try {
      const view = await api.post<AiProviderConfig>(`/ai-providers/${provider}/activate`);
      if (configOf(provider)) {
        list.value = list.value.map((item) => (item.provider === provider ? view : { ...item, isActive: false }));
      } else {
        list.value = [...list.value.map((item) => ({ ...item, isActive: false })), view];
      }
      noticeMessage.value = `已将 ${aiProviderName(provider)} 设为默认供应商`;
      return true;
    } catch (error) {
      errorMessage.value = messageOf(error, "设为默认供应商失败");
      return false;
    } finally {
      busyProvider.value = null;
    }
  }

  return {
    list,
    loading,
    saving,
    busyProvider,
    errorMessage,
    noticeMessage,
    testResults,
    defaultProvider,
    clearError,
    clearNotice,
    configOf,
    load,
    save,
    remove,
    test,
    activate,
  };
});
