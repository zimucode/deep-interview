<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { RouterLink, useRoute, useRouter } from "vue-router";

import { useConfirmDialogStore } from "@/stores/confirmDialog";
import { useInterviewStore } from "@/stores/interviews";
import { useReportStore } from "@/stores/reports";
import {
  formatElapsed,
  interviewEndReasonText,
  interviewPhaseText,
  interviewStatusText,
  interviewTurnLabel,
} from "@/utils/interview";
import { reportStatusHint, reportStatusText } from "@/utils/report";

const store = useInterviewStore();
const confirmDialog = useConfirmDialogStore();
const reportStore = useReportStore();
const route = useRoute();
const router = useRouter();

const answerText = ref("");
const localError = ref("");
const nowTick = ref(Date.now());
const chatLog = ref<HTMLElement | null>(null);
const isAtBottom = ref(true);

let planPollTimer: number | null = null;
let clockTimer: number | null = null;
let reportPollTimer: number | null = null;

const interviewId = computed(() => Number(route.params.id));
const detail = computed(() => {
  const value = store.current;
  return value && value.id === interviewId.value ? value : null;
});
const status = computed(() => detail.value?.status ?? "");
const isCreated = computed(() => status.value === "CREATED");
const isPlanReady = computed(() => status.value === "PLAN_READY");
const isPlanFailed = computed(() => status.value === "PLAN_FAILED");
const isInProgress = computed(() => status.value === "IN_PROGRESS");
const isEnded = computed(() => status.value === "FINISHED" || status.value === "ABORTED");
const displayError = computed(() => localError.value || store.errorMessage);

/** 已结束面试对应的报告状态（后端异步生成，这里读取真实状态而不是假进度）。 */
const reportStatus = computed(() => {
  const value = reportStore.current;
  return value && value.sessionId === interviewId.value ? value.status : null;
});
const reportIsGenerating = computed(
  () => reportStatus.value === "PENDING" || reportStatus.value === "GENERATING",
);

const currentItem = computed(() => {
  const value = detail.value;
  if (!value || value.progress.currentItemSeq === null) {
    return null;
  }
  return value.planOverview.find((item) => item.seq === value.progress.currentItemSeq) ?? null;
});

const currentMaxFollowups = computed(
  () => currentItem.value?.maxFollowups ?? detail.value?.budget?.maxFollowupsPerQuestion ?? 3,
);

const elapsedSeconds = computed<number | null>(() => {
  const value = detail.value;
  if (!value || !value.startedAt) {
    return null;
  }
  if (value.endedAt) {
    return value.elapsedSeconds;
  }
  const base = value.elapsedSeconds ?? 0;
  return base + Math.max(0, Math.floor((nowTick.value - store.lastSyncAt) / 1000));
});

const canSend = computed(
  () =>
    answerText.value.trim().length > 0 &&
    !store.streaming &&
    !store.acting &&
    !store.canRetryAnswer &&
    !(detail.value?.busy ?? false),
);
/** 输入框是否被锁定（面试官回复中、操作中、后端忙、有待重试回答）。 */
const inputLocked = computed(
  () =>
    store.streaming ||
    store.acting ||
    store.canRetryAnswer ||
    (detail.value?.busy ?? false),
);
const canHint = computed(
  () =>
    isInProgress.value &&
    !store.streaming &&
    !store.acting &&
    !(detail.value?.busy ?? false) &&
    (detail.value?.progress.currentItemHintUsed ?? 0) === 0,
);

function stopPlanPoll(): void {
  if (planPollTimer !== null) {
    window.clearTimeout(planPollTimer);
    planPollTimer = null;
  }
}

function schedulePlanPoll(): void {
  stopPlanPoll();
  planPollTimer = window.setTimeout(async () => {
    planPollTimer = null;
    await store.loadOne(interviewId.value, true);
    const value = detail.value;
    if (value && (value.status === "CREATED" || value.busy)) {
      schedulePlanPoll();
    }
  }, 1200);
}

watch(
  () => [detail.value?.status, detail.value?.busy] as const,
  ([nextStatus, busy]) => {
    if (nextStatus === "CREATED" || busy) {
      schedulePlanPoll();
    } else {
      stopPlanPoll();
    }
  },
  { immediate: true },
);

watch(
  () => store.lastSyncAt,
  () => {
    nowTick.value = Date.now();
  },
);

watch(
  () => [store.chatTurns.length, store.streamingContent, store.streaming, store.canRetryAnswer] as const,
  async () => {
    await nextTick();
    // 只滚动消息容器本身，不能 scrollIntoView —— 否则会把输入框和整个页面一起顶走。
    const el = chatLog.value;
    if (!el) {
      return;
    }
    // 用户往上翻历史时不强行拉回底部；否则新消息到来即自动贴底（DeepSeek 行为）。
    if (store.streaming || isAtBottom.value) {
      el.scrollTop = el.scrollHeight;
    }
  },
  { flush: "post" },
);

function onChatScroll(): void {
  const el = chatLog.value;
  if (!el) {
    return;
  }
  isAtBottom.value = el.scrollHeight - el.scrollTop - el.clientHeight < 48;
}

function scrollChatToBottom(): void {
  const el = chatLog.value;
  if (!el) {
    return;
  }
  isAtBottom.value = true;
  el.scrollTop = el.scrollHeight;
}

function goBack(): void {
  void router.push({ name: "interviews" });
}

async function startInterview(): Promise<void> {
  localError.value = "";
  await store.startInterview(interviewId.value);
}

async function retryPlan(): Promise<void> {
  localError.value = "";
  await store.retryPlan(interviewId.value);
}

async function requestHint(): Promise<void> {
  if (!canHint.value) {
    return;
  }
  localError.value = "";
  await store.hint(interviewId.value);
}

async function skipQuestion(): Promise<void> {
  if (store.streaming || store.acting || detail.value?.busy) {
    return;
  }
  if (!(await confirmDialog.open({
    title: "跳过当前这题？",
    message: "该题会标记为未完整评估，并直接进入下一题。",
    confirmText: "跳过",
  }))) {
    return;
  }
  localError.value = "";
  await store.skip(interviewId.value);
}

async function finishInterview(): Promise<void> {
  if (store.streaming || store.acting || detail.value?.busy) {
    return;
  }
  if (!(await confirmDialog.open({
    title: "结束本次模拟面试？",
    message: "结束后系统会异步生成分析报告，可以稍后回到「报告分析」查看。",
    confirmText: "结束面试",
  }))) {
    return;
  }
  localError.value = "";
  await store.finishInterview(interviewId.value);
}

/** 删除本场面试记录：与报告无关，进行中/已结束都能删（后端接口不校验报告状态）。 */
async function deleteInterview(): Promise<void> {
  const value = detail.value;
  if (!value) {
    return;
  }
  const confirmed = await confirmDialog.open({
    title: "删除这场面试记录？",
    message: "删除后不可恢复，本场对话、评估数据与已生成的报告会一并清除。",
    confirmText: "删除",
    danger: true,
  });
  if (!confirmed) {
    return;
  }
  localError.value = "";
  const ok = await store.removeInterview(value.id);
  if (ok) {
    await router.push({ name: "interviews" });
  }
}

async function sendAnswer(): Promise<void> {
  if (!canSend.value) {
    return;
  }
  const text = answerText.value.trim();
  if (text.length > 4000) {
    localError.value = "回答不能超过 4000 个字符";
    return;
  }
  localError.value = "";
  answerText.value = "";
  await store.submitAnswer(interviewId.value, text);
  if (store.errorMessage && !store.canRetryAnswer && !answerText.value) {
    // 参数校验等未提交成功的错误：把回答放回输入框，方便修改后再发。
    answerText.value = text;
  }
}

/** 重试某一条失败的回答（复用同一个 clientMessageId，服务端会用已保存的回答重新评估）。 */
async function retryTurn(clientMessageId: string | null): Promise<void> {
  if (!clientMessageId) {
    return;
  }
  localError.value = "";
  await store.retryTurn(clientMessageId);
}

watch(
  () => isEnded.value,
  async (ended) => {
    if (ended) {
      await loadReportStatus();
    }
  },
);

onMounted(async () => {
  clockTimer = window.setInterval(() => {
    nowTick.value = Date.now();
  }, 1000);
  if (!Number.isFinite(interviewId.value)) {
    await router.replace({ name: "interviews" });
    return;
  }
  await store.loadOne(interviewId.value);
  if (isEnded.value) {
    await loadReportStatus();
  }
});

/** 读取本场面试的报告状态；报告未生成时后端会补建任务。 */
async function loadReportStatus(): Promise<void> {
  await reportStore.loadOne(interviewId.value, true);
  if (reportIsGenerating.value && reportPollTimer === null) {
    reportPollTimer = window.setTimeout(() => {
      reportPollTimer = null;
      void loadReportStatus();
    }, 2500);
  }
}

function stopReportPoll(): void {
  if (reportPollTimer !== null) {
    window.clearTimeout(reportPollTimer);
    reportPollTimer = null;
  }
}

onBeforeUnmount(() => {
  stopPlanPoll();
  stopReportPoll();
  if (clockTimer !== null) {
    window.clearInterval(clockTimer);
    clockTimer = null;
  }
});
</script>

<template>
  <section class="stack interview-page">
    <header class="page-head">
      <div class="head-left">
        <button class="btn btn-ghost" type="button" @click="goBack">← 返回面试列表</button>
        <div>
          <div class="row title-row">
            <h1>{{ detail?.difficultyLabel || "模拟面试" }}</h1>
            <span v-if="detail" class="tag" :class="`status-${detail.status}`">
              {{ interviewStatusText(detail.status) }}
            </span>
          </div>
          <p v-if="detail" class="muted subtitle">
            Java 后端 · 共 {{ detail.questionCount }} 道主问题
            <template v-if="detail.resumeName"> · 简历：{{ detail.resumeName }}</template>
          </p>
        </div>
      </div>
      <div v-if="detail && detail.startedAt" class="elapsed-box">
        <span class="elapsed-label">已用时</span>
        <strong class="elapsed-value">{{ formatElapsed(elapsedSeconds) }}</strong>
      </div>
    </header>

    <p v-if="displayError" class="card notice error" role="alert">{{ displayError }}</p>

    <div v-if="store.detailLoading && !detail" class="card notice">加载中…</div>
    <div v-else-if="!detail" class="card notice">
      面试不存在，或已被删除。
      <RouterLink class="text-link" :to="{ name: 'interviews' }">返回面试列表 →</RouterLink>
    </div>

    <template v-else>
      <!-- 计划生成中 -->
      <section v-if="isCreated" class="card state-panel">
        <span class="spinner big" aria-hidden="true"></span>
        <div>
          <h2>正在生成面试计划…</h2>
          <p class="muted">
            AI 正在根据「{{ detail.resumeName || "已确认简历" }}」的简历快照生成
            {{ detail.questionCount }} 道主问题。页面会自动刷新。
          </p>
        </div>
      </section>

      <!-- 计划生成失败 -->
      <section v-else-if="isPlanFailed" class="card state-panel">
        <div class="fail-icon" aria-hidden="true">!</div>
        <div class="state-copy">
          <h2>面试计划生成失败</h2>
          <p class="muted">
            AI 生成的计划没有通过服务端校验，或模型暂时不可用。你可以重新生成一次。
          </p>
          <button class="btn btn-primary" type="button" :disabled="store.acting" @click="retryPlan">
            {{ store.acting ? "正在重新生成…" : "重新生成计划" }}
          </button>
        </div>
      </section>

      <!-- 计划预览 -->
      <template v-else-if="isPlanReady">
        <section class="card plan-panel">
          <div class="spread plan-head">
            <div>
              <h2>面试计划已就绪</h2>
              <p class="muted">这是本场面试的大纲。确认后开始答题，开始即记录用时。</p>
            </div>
            <span class="tag">按大纲推进 · 不限时长</span>
          </div>

          <div class="plan-stats">
            <div class="stat-card">
              <strong>{{ detail.questionCount }}</strong>
              <span class="muted">道主问题</span>
            </div>
            <div class="stat-card">
              <strong>{{ detail.budget?.maxFollowupsPerQuestion ?? 3 }}</strong>
              <span class="muted">每题最多追问</span>
            </div>
            <div class="stat-card">
              <strong>{{ detail.progress.mainTotal }}</strong>
              <span class="muted">计划题量</span>
            </div>
          </div>

          <ol class="plan-list">
            <li v-for="item in detail.planOverview" :key="item.seq" class="plan-item">
              <span class="plan-seq">{{ String(item.seq).padStart(2, "0") }}</span>
              <div class="plan-main">
                <div class="row plan-title">
                  <strong>{{ item.module }}</strong>
                  <span class="tag">{{ item.knowledgePoint }}</span>
                </div>
                <p class="muted small">
                  {{ interviewPhaseText(item.phase) }}
                  <template v-if="item.sourceRef"> · 来源：{{ item.sourceRef }}</template>
                </p>
              </div>
              <span class="muted small plan-followup">{{ item.maxFollowups }} 次追问</span>
            </li>
          </ol>

          <p class="muted small plan-note">
            每道主问题最多追问 {{ detail.budget?.maxFollowupsPerQuestion ?? 3 }} 次；回答达到合格线会立即换题。
            面试中可请求提示、跳过当前题或主动结束；刷新页面后可以继续。
          </p>

          <div class="row">
            <button
              class="btn btn-primary"
              type="button"
              :disabled="store.starting || store.acting"
              @click="startInterview"
            >
              {{ store.starting ? "正在准备第一题…" : "开始答题" }}
            </button>
            <span v-if="store.starting" class="muted small">AI 正在准备开场和第一题，请稍候…</span>
          </div>
        </section>
      </template>

      <!-- 面试室 -->
      <template v-else-if="isInProgress">
        <section class="card chat-shell">
          <div class="chat-top">
            <div class="row chat-meta">
              <span class="tag">{{ interviewPhaseText(detail.phase) }}</span>
              <span class="muted small">
                进度 {{ detail.progress.mainAsked }} / {{ detail.progress.mainTotal }} 题
              </span>
              <span class="muted small">
                本题追问 {{ detail.progress.currentItemFollowupsUsed }} / {{ currentMaxFollowups }}
              </span>
              <span class="muted small">累计追问 {{ detail.progress.followupsUsed }}</span>
              <span class="muted small">提示 {{ detail.progress.hintUsed }}</span>
            </div>
            <div class="row chat-actions">
              <button class="btn" type="button" :disabled="!canHint" @click="requestHint">
                {{ detail.progress.currentItemHintUsed > 0 ? "本题已用提示" : "请求提示" }}
              </button>
              <button
                class="btn"
                type="button"
                :disabled="store.streaming || store.acting || detail.busy"
                @click="skipQuestion"
              >
                跳过本题
              </button>
              <button
                class="btn btn-danger"
                type="button"
                :disabled="store.streaming || store.acting || detail.busy"
                @click="finishInterview"
              >
                结束面试
              </button>
              <button
                class="btn btn-danger"
                type="button"
                :disabled="store.streaming || store.acting || detail.busy || store.deletingId !== null"
                @click="deleteInterview"
              >
                {{ store.deletingId === detail.id ? "删除中…" : "删除记录" }}
              </button>
            </div>
          </div>

          <div ref="chatLog" class="chat-log" role="log" aria-live="polite" @scroll="onChatScroll">
            <p v-if="store.chatTurns.length === 0 && !store.streaming" class="muted chat-empty">
              正在等待面试官提问…
            </p>
            <article
              v-for="turn in store.chatTurns"
              :key="turn.key"
              class="turn"
              :class="[
                `role-${turn.role.toLowerCase()}`,
                `type-${turn.turnType.toLowerCase()}`,
                { 'turn-pending': turn.pending, 'turn-failed': turn.failed },
              ]"
            >
              <div class="turn-meta">
                {{ interviewTurnLabel(turn.role, turn.turnType) }}
                <template v-if="turn.followupDirection"> · 方向：{{ turn.followupDirection }}</template>
                <template v-if="turn.pending"> · 已提交，等待评估…</template>
              </div>
              <div class="bubble">{{ turn.content }}</div>
              <div v-if="turn.failed" class="turn-actions">
                <span class="muted small">这条回答没有完成评估，内容已保留，可重试：</span>
                <button
                  class="btn btn-small"
                  type="button"
                  :disabled="store.streaming || store.acting || !turn.clientMessageId"
                  @click="retryTurn(turn.clientMessageId)"
                >
                  重试
                </button>
              </div>
            </article>
            <article v-if="store.streaming" class="turn role-interviewer type-streaming">
              <div class="turn-meta">面试官 · 正在输入…</div>
              <div class="bubble streaming-bubble">
                {{ store.streamingContent || "…" }}<span class="cursor" aria-hidden="true"></span>
              </div>
            </article>
          </div>

          <button
            v-if="!isAtBottom"
            class="back-bottom"
            type="button"
            aria-label="回到底部"
            @click="scrollChatToBottom"
          >
            ↓ 回到底部
          </button>

          <div class="chat-input">
            <p v-if="store.canRetryAnswer && !store.streaming" class="muted small retry-hint">
              上一条回答没有完成评估，内容已保留在上方对话里，请点击该条消息右下角的「重试」；也可以点「跳过本题」继续。
            </p>
            <div class="input-box" :class="{ disabled: inputLocked }">
              <textarea
                id="interview-answer"
                v-model="answerText"
                class="answer-input"
                rows="3"
                maxlength="4000"
                aria-label="你的回答"
                :disabled="inputLocked"
                placeholder="组织一下语言，像真实面试一样回答…（Ctrl + Enter 发送）"
                @keydown.ctrl.enter.prevent="sendAnswer"
                @keydown.meta.enter.prevent="sendAnswer"
              ></textarea>
              <div class="input-actions">
                <span class="muted small">{{ answerText.length }} / 4000</span>
                <span class="muted small input-tip">Ctrl + Enter 发送</span>
                <button
                  class="btn btn-primary btn-send"
                  type="button"
                  :disabled="!canSend"
                  @click="sendAnswer"
                >
                  {{ store.streaming ? "面试官正在回复…" : "发送" }}
                </button>
              </div>
            </div>
            <p class="muted small disclaimer">
              AI 模拟面试仅用于练习参考，不代表真实招聘结论。
            </p>
          </div>
        </section>
      </template>

      <!-- 已结束：报告占位加载动画 -->
      <template v-else-if="isEnded">
        <section class="card finish-panel">
          <div class="spread finish-head">
            <div>
              <h2>面试已结束</h2>
              <p class="muted">
                {{ interviewEndReasonText(detail.endReason) }} · {{ detail.difficultyLabel }} ·
                {{ detail.questionCount }} 题
              </p>
            </div>
            <span class="tag">对话已保存</span>
          </div>

          <div class="finish-stats">
            <div class="stat-card">
              <strong>{{ detail.progress.mainAsked }}</strong>
              <span class="muted">已问主问题</span>
            </div>
            <div class="stat-card">
              <strong>{{ detail.progress.followupsUsed }}</strong>
              <span class="muted">追问次数</span>
            </div>
            <div class="stat-card">
              <strong>{{ formatElapsed(detail.elapsedSeconds) }}</strong>
              <span class="muted">面试用时</span>
            </div>
          </div>

          <div class="report-loading" role="status" aria-live="polite">
            <span v-if="reportIsGenerating" class="spinner" aria-hidden="true"></span>
            <div class="report-copy">
              <strong>{{ reportStatusText(reportStatus) }}</strong>
              <p class="muted">
                {{ reportStatusHint(reportStatus) }}
              </p>
              <div v-if="reportIsGenerating" class="report-progress" aria-hidden="true"><span></span></div>
            </div>
          </div>

          <div class="row">
            <RouterLink class="btn" :to="{ name: 'interviews' }">返回面试列表</RouterLink>
            <RouterLink class="btn btn-primary" :to="{ name: 'report-detail', params: { id: detail.id } }">
              查看分析报告
            </RouterLink>
            <RouterLink class="btn" :to="{ name: 'reports' }">全部报告</RouterLink>
            <button
              class="btn btn-danger"
              type="button"
              :disabled="store.deletingId !== null"
              @click="deleteInterview"
            >
              {{ store.deletingId === detail.id ? "删除中…" : "删除这条记录" }}
            </button>
          </div>

          <details v-if="detail.turns.length" class="history">
            <summary>查看本次对话（{{ detail.turns.length }} 条）</summary>
            <div class="history-log">
              <article
                v-for="turn in detail.turns"
                :key="turn.id ?? turn.seq"
                class="turn"
                :class="[`role-${turn.role.toLowerCase()}`, `type-${turn.turnType.toLowerCase()}`]"
              >
                <div class="turn-meta">
                  {{ interviewTurnLabel(turn.role, turn.turnType) }}
                  <template v-if="turn.followupDirection"> · 方向：{{ turn.followupDirection }}</template>
                </div>
                <div class="bubble">{{ turn.content }}</div>
              </article>
            </div>
          </details>
        </section>
      </template>

      <section v-else class="card notice">
        当前状态：{{ interviewStatusText(detail.status) }}。请稍后刷新页面。
      </section>
    </template>
  </section>
</template>

<style scoped>
h1 {
  font-size: 22px;
  margin: 0;
}

h2 {
  font-size: 17px;
  margin: 0 0 4px;
}

p {
  margin: 0;
}

.interview-page {
  gap: 16px;
}

.page-head {
  align-items: center;
  display: flex;
  gap: 16px;
  justify-content: space-between;
}

.head-left {
  align-items: center;
  display: flex;
  gap: 12px;
  min-width: 0;
}

.title-row {
  flex-wrap: wrap;
  gap: 10px;
}

.subtitle {
  font-size: 13px;
}

.btn-ghost {
  border-color: transparent;
  color: var(--color-muted);
  padding: 6px 10px;
  white-space: nowrap;
}

.elapsed-box {
  align-items: flex-end;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
}

.elapsed-label {
  color: var(--color-muted);
  font-size: 12px;
}

.elapsed-value {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 22px;
  letter-spacing: 0.02em;
}

.notice {
  color: var(--color-muted);
  padding: 20px;
}

.notice.error {
  color: var(--color-danger);
}

.small {
  font-size: 12px;
}

.text-link {
  color: var(--color-accent);
  font-size: 13px;
}

.state-panel {
  align-items: center;
  display: flex;
  gap: 20px;
  padding: 28px 24px;
}

.state-panel p {
  line-height: 1.7;
  margin-top: 4px;
  max-width: 680px;
}

.state-copy {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: flex-start;
}

.fail-icon {
  align-items: center;
  background: #fdecec;
  border-radius: 999px;
  color: var(--color-danger);
  display: flex;
  flex-shrink: 0;
  font-size: 22px;
  font-weight: 700;
  height: 44px;
  justify-content: center;
  width: 44px;
}

.spinner {
  animation: spin 0.9s linear infinite;
  border: 3px solid var(--color-accent-soft);
  border-radius: 999px;
  border-top-color: var(--color-accent);
  flex-shrink: 0;
  height: 26px;
  width: 26px;
}

.spinner.big {
  height: 38px;
  width: 38px;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.plan-panel {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 22px 24px;
}

.plan-head p {
  font-size: 13px;
}

.plan-stats,
.finish-stats {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.stat-card {
  align-items: baseline;
  background: #f8fafc;
  border-radius: 10px;
  display: flex;
  gap: 8px;
  padding: 12px 14px;
}

.stat-card strong {
  font-size: 20px;
}

.stat-card .muted {
  font-size: 12px;
}

.plan-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  list-style: none;
  margin: 0;
  padding: 0;
}

.plan-item {
  align-items: center;
  border-top: 1px solid var(--color-border);
  display: flex;
  gap: 14px;
  padding: 10px 0;
}

.plan-seq {
  color: var(--color-accent);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 13px;
  min-width: 22px;
}

.plan-main {
  flex: 1;
  min-width: 0;
}

.plan-title {
  flex-wrap: wrap;
  gap: 8px;
}

.plan-title strong {
  font-size: 14px;
}

.plan-main p {
  margin-top: 4px;
}

.plan-followup {
  flex-shrink: 0;
}

.plan-note {
  line-height: 1.7;
}

.chat-top {
  align-items: flex-start;
  border-bottom: 1px solid var(--color-border);
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px 20px;
}

.chat-meta {
  flex-wrap: wrap;
  gap: 10px;
}

.chat-actions {
  flex-wrap: wrap;
  gap: 8px;
}

/* 面试室：对话记录与输入框合并为一块，固定高度，模拟 DeepSeek 的单栏对话面板 */
.chat-shell {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 220px);
  min-height: 460px;
  overflow: hidden;
  padding: 0;
  position: relative;
}

.chat-log {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 18px;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 22px 20px;
  scrollbar-gutter: stable;
}

.back-bottom {
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  bottom: 12px;
  box-shadow: var(--shadow-card);
  color: var(--color-accent);
  font-size: 12px;
  left: 50%;
  line-height: 1;
  padding: 7px 14px;
  position: absolute;
  transform: translateX(-50%);
  z-index: 2;
}

.back-bottom:hover {
  border-color: var(--color-accent);
}

.chat-empty {
  padding: 18px 0;
  text-align: center;
}

.turn {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-width: 82%;
}

.turn-meta {
  color: var(--color-muted);
  font-size: 12px;
}

.bubble {
  border: 1px solid var(--color-border);
  border-radius: 4px 14px 14px 14px;
  line-height: 1.75;
  padding: 11px 14px;
  white-space: pre-wrap;
  word-break: break-word;
}

.role-candidate {
  align-self: flex-end;
  align-items: flex-end;
}

.role-candidate .bubble {
  background: var(--color-accent);
  border-color: var(--color-accent);
  border-radius: 14px 4px 14px 14px;
  color: #fff;
}

.type-hint .bubble {
  background: #fff8e6;
  border-color: #efd898;
}

.type-closing .bubble {
  background: #f1f5f9;
}

.type-streaming .bubble {
  background: #f8fafc;
}

.turn-pending .bubble {
  opacity: 0.75;
}

.turn-failed .bubble {
  background: #fdecec;
  border-color: #f0b4b4;
  color: #9c2f2f;
}

.turn-actions {
  align-items: center;
  display: flex;
  gap: 10px;
  justify-content: flex-end;
}

.btn-small {
  font-size: 12px;
  padding: 4px 12px;
}

.streaming-bubble {
  min-height: 42px;
}

.cursor {
  animation: blink 1s step-start infinite;
  border-right: 2px solid var(--color-accent);
  display: inline-block;
  height: 1.1em;
  margin-left: 2px;
  vertical-align: text-bottom;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

.chat-input {
  border-top: 1px solid var(--color-border);
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  gap: 10px;
  position: relative;
  z-index: 1;
  padding: 14px 20px 16px;
}

.retry-hint {
  background: #fff8e6;
  border: 1px solid #efd898;
  border-radius: 10px;
  line-height: 1.6;
  padding: 8px 12px;
}

.input-box {
  background: #fff;
  border: 1px solid var(--color-border);
  border-radius: 14px;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 10px 12px;
  transition: border-color 0.15s ease;
}

.input-box:focus-within {
  border-color: var(--color-accent);
}

.input-box.disabled {
  opacity: 0.7;
}

.answer-input {
  background: transparent;
  border: none;
  color: inherit;
  font: inherit;
  line-height: 1.7;
  min-height: 66px;
  outline: none;
  padding: 4px 2px;
  resize: none;
  width: 100%;
}

.answer-input:disabled {
  cursor: not-allowed;
}

.input-actions {
  align-items: center;
  display: flex;
  gap: 14px;
}

.input-actions .small:first-child {
  margin-right: auto;
}

.input-tip {
  margin-right: auto;
}

.btn-send {
  min-width: 84px;
}

.disclaimer {
  line-height: 1.6;
}

.finish-panel {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 22px 24px;
}

.finish-head p {
  font-size: 13px;
}

.report-loading {
  align-items: center;
  background: #f8fafc;
  border: 1px solid var(--color-border);
  border-radius: 12px;
  display: flex;
  gap: 16px;
  padding: 18px 20px;
}

.report-copy {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
}

.report-copy strong {
  font-size: 15px;
}

.report-copy p {
  font-size: 12px;
  line-height: 1.6;
}

.report-progress {
  background: #e6ecf5;
  border-radius: 999px;
  height: 6px;
  margin-top: 6px;
  overflow: hidden;
  position: relative;
}

.report-progress span {
  animation: report-slide 1.6s ease-in-out infinite;
  background: linear-gradient(90deg, #8fb8ff, var(--color-accent));
  border-radius: inherit;
  display: block;
  height: 100%;
  width: 36%;
}

@keyframes report-slide {
  0% {
    transform: translateX(-120%);
  }
  100% {
    transform: translateX(320%);
  }
}

.history {
  border-top: 1px solid var(--color-border);
  padding-top: 14px;
}

.history summary {
  color: var(--color-accent);
  cursor: pointer;
  font-size: 13px;
}

.history-log {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 14px;
  max-height: 48vh;
  overflow-y: auto;
  padding-right: 4px;
}

@media (max-width: 820px) {
  .page-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .head-left {
    align-items: flex-start;
    flex-direction: column;
  }

  .turn {
    max-width: 94%;
  }

  .plan-stats,
  .finish-stats {
    grid-template-columns: 1fr;
  }

  .chat-actions {
    width: 100%;
  }

  .chat-actions .btn {
    flex: 1;
  }

  .report-loading {
    align-items: flex-start;
  }

  .chat-shell {
    height: auto;
    max-height: none;
    min-height: 0;
  }

  .chat-log {
    flex: none;
    max-height: 60vh;
  }

  .input-tip {
    display: none;
  }
}
</style>
