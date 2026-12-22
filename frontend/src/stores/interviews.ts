import { computed, ref } from "vue";
import { defineStore } from "pinia";

import { api, ApiError } from "@/api/http";
import type {
  InterviewChatTurn,
  InterviewDetail,
  InterviewLocalTurn,
  InterviewOptions,
  InterviewSummary,
} from "@/api/types";

interface CreateInterviewPayload {
  resumeId: number;
  direction: string;
  difficulty: string;
  skillTreeId?: number | null;
}

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

function newClientMessageId(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `msg-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export const useInterviewStore = defineStore("interviews", () => {
  const options = ref<InterviewOptions | null>(null);
  const optionsLoading = ref(false);
  const list = ref<InterviewSummary[]>([]);
  const listLoading = ref(false);

  const current = ref<InterviewDetail | null>(null);
  const detailLoading = ref(false);
  const creating = ref(false);
  const starting = ref(false);
  const acting = ref(false);
  /** 正在删除的面试 id；null 表示没有进行中的删除。 */
  const deletingId = ref<number | null>(null);
  const streaming = ref(false);
  const streamingContent = ref("");
  const errorMessage = ref("");

  /** 最近一次从服务端同步 elapsedSeconds 的本地时间，用于已用时走秒。 */
  const lastSyncAt = ref(Date.now());
  /** 乐观上屏的“我的回答”：发送即显示，服务端落库后由服务端 turns 接管。 */
  const localTurns = ref<InterviewLocalTurn[]>([]);
  /** 存在失败待重试的回答时为 true（此时禁止再发新回答，避免答题顺序错乱）。 */
  const canRetryAnswer = computed(() => localTurns.value.some((item) => item.state === "failed"));

  function clearError(): void {
    errorMessage.value = "";
  }

  async function loadOptions(): Promise<void> {
    optionsLoading.value = true;
    try {
      options.value = await api.get<InterviewOptions>("/interviews/options");
    } catch (error) {
      errorMessage.value = messageOf(error, "加载面试配置失败");
    } finally {
      optionsLoading.value = false;
    }
  }

  async function loadList(): Promise<void> {
    listLoading.value = true;
    try {
      list.value = await api.get<InterviewSummary[]>("/interviews");
    } catch (error) {
      errorMessage.value = messageOf(error, "加载面试列表失败");
    } finally {
      listLoading.value = false;
    }
  }

  async function loadOne(id: number, silent = false): Promise<void> {
    if (!silent) {
      detailLoading.value = true;
      errorMessage.value = "";
    }
    if (!current.value || current.value.id !== id) {
      // 切换到另一场面试时，本地乐观气泡不再适用。
      localTurns.value = [];
    }
    try {
      current.value = await api.get<InterviewDetail>(`/interviews/${id}`);
      lastSyncAt.value = Date.now();
    } catch (error) {
      if (!silent) {
        errorMessage.value = messageOf(error, "加载面试详情失败");
        current.value = null;
      }
    } finally {
      if (!silent) {
        detailLoading.value = false;
      }
    }
  }

  async function createInterview(payload: CreateInterviewPayload): Promise<InterviewDetail | null> {
    creating.value = true;
    errorMessage.value = "";
    try {
      const created = await api.post<InterviewDetail>("/interviews", payload);
      current.value = created;
      lastSyncAt.value = Date.now();
      localTurns.value = [];
      return created;
    } catch (error) {
      errorMessage.value = messageOf(error, "创建面试失败");
      return null;
    } finally {
      creating.value = false;
    }
  }

  async function retryPlan(id: number): Promise<void> {
    acting.value = true;
    errorMessage.value = "";
    try {
      current.value = await api.post<InterviewDetail>(`/interviews/${id}/plan`);
      lastSyncAt.value = Date.now();
    } catch (error) {
      errorMessage.value = messageOf(error, "重新生成计划失败");
    } finally {
      acting.value = false;
    }
  }

  async function startInterview(id: number): Promise<void> {
    starting.value = true;
    errorMessage.value = "";
    try {
      current.value = await api.post<InterviewDetail>(`/interviews/${id}/start`);
      lastSyncAt.value = Date.now();
    } catch (error) {
      errorMessage.value = messageOf(error, "开始面试失败");
    } finally {
      starting.value = false;
    }
  }

  async function hint(id: number): Promise<void> {
    acting.value = true;
    errorMessage.value = "";
    try {
      current.value = await api.post<InterviewDetail>(`/interviews/${id}/hint`);
      lastSyncAt.value = Date.now();
    } catch (error) {
      errorMessage.value = messageOf(error, "请求提示失败");
    } finally {
      acting.value = false;
    }
  }

  async function skip(id: number): Promise<void> {
    acting.value = true;
    errorMessage.value = "";
    try {
      current.value = await api.post<InterviewDetail>(`/interviews/${id}/skip`);
      lastSyncAt.value = Date.now();
      localTurns.value = [];
    } catch (error) {
      errorMessage.value = messageOf(error, "跳过失败");
    } finally {
      acting.value = false;
    }
  }

  async function finishInterview(id: number): Promise<void> {
    acting.value = true;
    errorMessage.value = "";
    try {
      current.value = await api.post<InterviewDetail>(`/interviews/${id}/finish`);
      lastSyncAt.value = Date.now();
      localTurns.value = [];
    } catch (error) {
      errorMessage.value = messageOf(error, "结束面试失败");
    } finally {
      acting.value = false;
    }
  }

  /**
   * 删除一场面试记录（后端 DELETE /interviews/{id}）。
   * 成功返回 true 并将该条从本地列表移除；失败返回 false，错误写入 errorMessage。
   */
  async function removeInterview(id: number): Promise<boolean> {
    if (deletingId.value !== null || streaming.value) {
      return false;
    }
    deletingId.value = id;
    errorMessage.value = "";
    try {
      await api.delete<void>(`/interviews/${id}`);
      list.value = list.value.filter((item) => item.id !== id);
      if (current.value?.id === id) {
        current.value = null;
        localTurns.value = [];
      }
      return true;
    } catch (error) {
      errorMessage.value = messageOf(error, "删除面试记录失败");
      return false;
    } finally {
      deletingId.value = null;
    }
  }

  function applyStateEvent(value: unknown): void {
    if (!value || typeof value !== "object") {
      return;
    }
    const data = value as Record<string, unknown>;
    const detail = current.value;
    if (!detail) {
      return;
    }
    if (typeof data.status === "string") {
      detail.status = data.status;
    }
    if (typeof data.phase === "string") {
      detail.phase = data.phase;
    } else if (data.phase === null) {
      detail.phase = null;
    }
    if (typeof data.elapsedSeconds === "number") {
      detail.elapsedSeconds = data.elapsedSeconds;
    }
    if (typeof data.mainAsked === "number") {
      detail.progress.mainAsked = data.mainAsked;
    }
    if (typeof data.mainTotal === "number") {
      detail.progress.mainTotal = data.mainTotal;
    }
    if (typeof data.followupsUsed === "number") {
      detail.progress.followupsUsed = data.followupsUsed;
    }
    if (typeof data.hintUsed === "number") {
      detail.progress.hintUsed = data.hintUsed;
    }
    if ("currentItemSeq" in data) {
      detail.progress.currentItemSeq =
        typeof data.currentItemSeq === "number" ? data.currentItemSeq : null;
    }
    if (typeof data.currentItemHintUsed === "number") {
      detail.progress.currentItemHintUsed = data.currentItemHintUsed;
    }
    if (typeof data.currentItemFollowupsUsed === "number") {
      detail.progress.currentItemFollowupsUsed = data.currentItemFollowupsUsed;
    }
    lastSyncAt.value = Date.now();
  }

  function markLocalState(clientMessageId: string, state: InterviewLocalTurn["state"]): void {
    const target = localTurns.value.find((item) => item.clientMessageId === clientMessageId);
    if (target) {
      target.state = state;
    }
  }

  function removeLocalTurn(clientMessageId: string): void {
    localTurns.value = localTurns.value.filter((item) => item.clientMessageId !== clientMessageId);
  }

  /**
   * 提交回答并消费 SSE。
   * 本地先乐观上屏（sending）；成功置为 done，失败置为 failed 以便用户点该条气泡重试。
   */
  async function streamAnswer(id: number, clientMessageId: string, content: string): Promise<void> {
    if (streaming.value) {
      return;
    }
    streaming.value = true;
    streamingContent.value = "";
    errorMessage.value = "";
    let failed = false;
    try {
      await api.streamPost<Record<string, unknown>>(
        `/interviews/${id}/turns`,
        { clientMessageId, content },
        (event, data) => {
          if (event === "message") {
            const delta = data.delta;
            if (typeof delta === "string") {
              streamingContent.value += delta;
            }
          } else if (event === "state") {
            applyStateEvent(data);
          } else if (event === "error") {
            failed = true;
            errorMessage.value =
              typeof data.message === "string" ? data.message : "面试评估暂时失败，请稍后重试";
          }
        },
      );
      await loadOne(id, true);
      if (failed) {
        // 评估失败：服务端已保存这条回答，保留本地气泡并标记为可重试。
        markLocalState(clientMessageId, "failed");
      } else {
        // 成功：服务端 turns 已包含这条回答，移除本地乐观气泡避免重复。
        removeLocalTurn(clientMessageId);
      }
    } catch (error) {
      const message = messageOf(error, "提交回答失败");
      if (error instanceof ApiError && error.status !== 409 && error.status < 500) {
        // 4xx（参数校验等）：服务端未落库，移除本地气泡，由输入框把原文还给用户。
        removeLocalTurn(clientMessageId);
      } else {
        // 网络/服务端异常：回答已由服务端保存（同一 clientMessageId 可重试），保留气泡并允许重试。
        markLocalState(clientMessageId, "failed");
      }
      await loadOne(id, true);
      errorMessage.value = message;
    } finally {
      streaming.value = false;
      streamingContent.value = "";
    }
  }

  async function submitAnswer(id: number, content: string): Promise<void> {
    if (streaming.value) {
      return;
    }
    const trimmed = content.trim();
    const clientMessageId = newClientMessageId();
    // 记录发送前服务端已有的候选人回答条数，用于把本地乐观气泡精确对齐到服务端轮次。
    const candidateBaseline = current.value
      ? current.value.turns.filter((turn) => turn.role === "CANDIDATE").length
      : 0;
    localTurns.value = [
      ...localTurns.value,
      {
        clientMessageId,
        interviewId: id,
        content: trimmed,
        createdAt: new Date().toISOString(),
        state: "sending",
        candidateBaseline,
      },
    ];
    await streamAnswer(id, clientMessageId, trimmed);
  }

  /** 重试某一条失败的回答：复用同一个 clientMessageId，服务端会用已保存的回答重新评估。 */
  async function retryTurn(clientMessageId: string): Promise<void> {
    const target = localTurns.value.find((item) => item.clientMessageId === clientMessageId);
    if (!target || streaming.value) {
      return;
    }
    markLocalState(clientMessageId, "sending");
    await streamAnswer(target.interviewId, clientMessageId, target.content);
  }

  /**
   * 聊天区统一渲染顺序：服务端 turns + 尚未落库/失败待重试的本地回答。
   */
  const chatTurns = computed<InterviewChatTurn[]>(() => {
    const detail = current.value;
    if (!detail) {
      return [];
    }
    const locals = localTurns.value.filter((item) => item.interviewId === detail.id);
    // 服务端 candidate turn 没有 clientMessageId，但每条本地回答都记录了发送前
    // 服务端已有的 CANDIDATE 轮次数（candidateBaseline），据此可精确定位对应的服务端轮次。
    const candidateIndexes = detail.turns
      .map((turn, index) => (turn.role === "CANDIDATE" ? index : -1))
      .filter((index) => index >= 0);
    const ownerByServerIndex = new Map<number, InterviewLocalTurn>();
    const usedLocals = new Set<string>();
    for (const local of locals) {
      if (local.candidateBaseline >= candidateIndexes.length) {
        // 服务端还没落库这条回答（仍在流式处理中），先按本地气泡渲染在末尾。
        continue;
      }
      const serverIndex = candidateIndexes[local.candidateBaseline];
      if (ownerByServerIndex.has(serverIndex)) {
        continue;
      }
      const serverTurn = detail.turns[serverIndex];
      if (!serverTurn) {
        continue;
      }
      if ((serverTurn.content ?? "").trim() !== local.content.trim()) {
        // 内容不一致说明服务端顺序与预期不同，放弃对齐，按本地气泡单独渲染。
        continue;
      }
      ownerByServerIndex.set(serverIndex, local);
      usedLocals.add(local.clientMessageId);
    }

    const result: InterviewChatTurn[] = detail.turns.map((turn, index) => {
      const local = ownerByServerIndex.get(index);
      return {
        key: `server-${turn.id ?? turn.seq}`,
        role: turn.role,
        turnType: turn.turnType,
        content: turn.content ?? "",
        createdAt: turn.createdAt,
        followupDirection: turn.followupDirection,
        pending: local ? local.state === "sending" : false,
        failed: local ? local.state === "failed" : false,
        clientMessageId: local?.clientMessageId ?? null,
      };
    });
    // 尚未落库（发送中）或失败待重试且服务端未确认的本地回答追加在末尾。
    for (const local of locals) {
      if (usedLocals.has(local.clientMessageId)) {
        continue;
      }
      result.push({
        key: `local-${local.clientMessageId}`,
        role: "CANDIDATE",
        turnType: "ANSWER",
        content: local.content,
        createdAt: local.createdAt,
        followupDirection: null,
        pending: local.state === "sending",
        failed: local.state === "failed",
        clientMessageId: local.clientMessageId,
      });
    }
    return result;
  });

  return {
    options,
    optionsLoading,
    list,
    listLoading,
    current,
    detailLoading,
    creating,
    starting,
    acting,
    deletingId,
    streaming,
    streamingContent,
    errorMessage,
    lastSyncAt,
    localTurns,
    canRetryAnswer,
    chatTurns,
    clearError,
    loadOptions,
    loadList,
    loadOne,
    createInterview,
    retryPlan,
    startInterview,
    hint,
    skip,
    finishInterview,
    removeInterview,
    submitAnswer,
    retryTurn,
  };
});
