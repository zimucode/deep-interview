<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { RouterLink, useRouter } from "vue-router";

import { useConfirmDialogStore } from "@/stores/confirmDialog";
import { useInterviewStore } from "@/stores/interviews";
import { useResumeStore } from "@/stores/resumes";
import { useSkillTreeStore } from "@/stores/skillTrees";
import { formatDateTime, formatElapsed, interviewPhaseText, interviewStatusText } from "@/utils/interview";

const store = useInterviewStore();
const confirmDialog = useConfirmDialogStore();
const resumeStore = useResumeStore();
const skillTreeStore = useSkillTreeStore();
const router = useRouter();

const initializing = ref(true);
const direction = ref("");
const difficulty = ref("");
const resumeId = ref<number | null>(null);
const skillTreeId = ref<number | null>(null);
const localError = ref("");

function timeOf(value: string | null): number {
  if (!value) {
    return 0;
  }
  const time = new Date(value).getTime();
  return Number.isNaN(time) ? 0 : time;
}

const readyResumes = computed(() =>
  resumeStore.resumes
    .filter((item) => item.status === "READY")
    .slice()
    .sort((a, b) => timeOf(b.confirmedAt) - timeOf(a.confirmedAt)),
);

const selectedDifficultyOption = computed(
  () => store.options?.difficulties.find((item) => item.value === difficulty.value) ?? null,
);

const displayError = computed(
  () => localError.value || store.errorMessage || resumeStore.errorMessage || skillTreeStore.errorMessage || "",
);

const canStart = computed(
  () =>
    Boolean(direction.value && difficulty.value && resumeId.value !== null) &&
    readyResumes.value.length > 0 &&
    !store.creating,
);

function directionLabel(value: string): string {
  return store.options?.directions.find((item) => item.value === value)?.label ?? value;
}

function actionText(status: string): string {
  switch (status) {
    case "IN_PROGRESS":
      return "继续面试";
    case "FINISHED":
      return "查看";
    case "PLAN_READY":
      return "进入面试";
    default:
      return "查看进度";
  }
}

async function initialize(): Promise<void> {
  localError.value = "";
  store.clearError();
  initializing.value = true;
  await Promise.all([store.loadOptions(), store.loadList(), resumeStore.load(), skillTreeStore.loadList()]);
  const options = store.options;
  if (options) {
    if (!options.directions.some((item) => item.value === direction.value)) {
      direction.value = options.directions[0]?.value ?? "";
    }
    if (!options.difficulties.some((item) => item.value === difficulty.value)) {
      difficulty.value =
        options.difficulties.find((item) => item.value === "JUNIOR")?.value ??
        options.difficulties[0]?.value ??
        "";
    }
  }
  if (resumeId.value === null || !readyResumes.value.some((item) => item.id === resumeId.value)) {
    resumeId.value = readyResumes.value[0]?.id ?? null;
  }
  if (skillTreeId.value === null || !skillTreeStore.trees.some((item) => item.id === skillTreeId.value)) {
    // 默认绑定第一棵可用树（内置 Java 后端树）
    skillTreeId.value = skillTreeStore.trees[0]?.id ?? null;
  }
  initializing.value = false;
}

async function startCreate(): Promise<void> {
  localError.value = "";
  if (!direction.value) {
    localError.value = "请选择面试方向";
    return;
  }
  if (!difficulty.value) {
    localError.value = "请选择面试难度";
    return;
  }
  if (resumeId.value === null) {
    localError.value = "请选择一版可用的简历";
    return;
  }
  const created = await store.createInterview({
    resumeId: resumeId.value,
    direction: direction.value,
    difficulty: difficulty.value,
    skillTreeId: skillTreeId.value,
  });
  if (created) {
    await router.push({ name: "interview-detail", params: { id: String(created.id) } });
  }
}

async function refresh(): Promise<void> {
  localError.value = "";
  store.clearError();
  await Promise.all([store.loadOptions(), store.loadList(), resumeStore.load()]);
}

async function removeInterview(id: number, label: string, status: string): Promise<void> {
  const extra = status === "IN_PROGRESS"
    ? "这是一场进行中的面试，删除后无法恢复，已作答的内容也会一并清除。"
    : "";
  const confirmed = await confirmDialog.open({
    title: `删除「${label}」面试记录？`,
    message: `删除后不可恢复。${extra ? `\n${extra}` : ""}`,
    confirmText: "删除",
    danger: true,
  });
  if (!confirmed) {
    return;
  }
  localError.value = "";
  await store.removeInterview(id);
}

onMounted(() => {
  void initialize();
});
</script>

<template>
  <section class="stack">
    <header class="page-head">
      <span class="eyebrow">AI 文字模拟面试</span>
      <h1>模拟面试</h1>
      <p class="muted">
        选择方向、难度和一版可用简历，按面试大纲逐题进行。不设时长限制，每题最多追问 3 次。
      </p>
    </header>

    <p v-if="displayError" class="card notice error" role="alert">{{ displayError }}</p>

    <section class="card setup-card">
      <div class="setup-head">
        <div>
          <h2>开始新面试</h2>
          <p class="muted">只可选择已确认的 READY 简历，创建时会自动保存本次使用的简历快照。</p>
        </div>
        <span class="tag">按大纲推进 · 不限时长</span>
      </div>

      <div class="form-grid">
        <div class="field">
          <label for="interview-direction">面试方向</label>
          <select
            id="interview-direction"
            v-model="direction"
            class="input"
            :disabled="store.optionsLoading || initializing"
          >
            <option
              v-for="item in store.options?.directions ?? []"
              :key="item.value"
              :value="item.value"
            >
              {{ item.label }}
            </option>
          </select>
        </div>

        <div class="field">
          <label for="interview-resume">使用简历</label>
          <select
            v-if="readyResumes.length"
            id="interview-resume"
            v-model.number="resumeId"
            class="input"
            :disabled="initializing"
          >
            <option v-for="item in readyResumes" :key="item.id" :value="item.id">
              {{ item.name }}（确认于 {{ formatDateTime(item.confirmedAt) }}）
            </option>
          </select>
          <div v-else class="empty-resume">
            <span class="muted">还没有可用的简历版本，需要先确认一版简历。</span>
            <RouterLink class="text-link" :to="{ name: 'resumes' }">
              去「我的简历」确认一版 →
            </RouterLink>
          </div>
        </div>

        <div class="field">
          <label for="interview-skill-tree">知识树</label>
          <select
            id="interview-skill-tree"
            v-model.number="skillTreeId"
            class="input"
            :disabled="initializing"
          >
            <option v-for="item in skillTreeStore.trees" :key="item.id" :value="item.id">
              {{ item.name }}（{{ item.leafCount }} 个知识点）
            </option>
            <option :value="null">不绑定知识树（旧版出题）</option>
          </select>
          <p class="muted field-tip">绑定后基础题从树内候选池抽取，报告可关联知识点掌握度。</p>
        </div>
      </div>

      <div class="field">
        <label>面试难度</label>
        <div class="difficulty-grid" role="radiogroup" aria-label="面试难度">
          <button
            v-for="item in store.options?.difficulties ?? []"
            :key="item.value"
            type="button"
            role="radio"
            class="difficulty-card"
            :class="{ active: difficulty === item.value }"
            :aria-checked="difficulty === item.value"
            @click="difficulty = item.value"
          >
            <span class="difficulty-top">
              <strong>{{ item.label }}</strong>
              <span class="tag">{{ item.questionCount }} 题</span>
            </span>
            <span class="muted mix">
              基础 {{ item.mix.basic }} · 项目 {{ item.mix.project }} · 场景 {{ item.mix.scenario }} ·
              并发 {{ item.mix.concurrency }}
            </span>
          </button>
        </div>
      </div>

      <p v-if="selectedDifficultyOption" class="muted tip">
        本场共 {{ selectedDifficultyOption.questionCount }} 道主问题：含基础
        {{ selectedDifficultyOption.mix.basic }} 题、项目 {{ selectedDifficultyOption.mix.project }} 题、场景
        {{ selectedDifficultyOption.mix.scenario }} 题、并发
        {{ selectedDifficultyOption.mix.concurrency }} 题。不设倒计时，完成大纲题目后结束。
      </p>

      <div class="setup-actions">
        <button
          class="btn btn-primary"
          type="button"
          :disabled="!canStart || initializing || store.creating"
          @click="startCreate"
        >
          {{ store.creating ? "正在创建…" : "开始面试" }}
        </button>
        <span v-if="initializing" class="muted">正在加载面试配置…</span>
        <span v-else-if="!readyResumes.length" class="muted">需要至少一版可用简历才能开始</span>
      </div>
    </section>

    <section class="stack records">
      <div class="spread section-head">
        <div>
          <h2>面试记录</h2>
          <p class="muted">进行中的面试会保存在这里，可以随时回来继续。</p>
        </div>
        <button
          class="btn"
          type="button"
          :disabled="store.listLoading || resumeStore.loading"
          @click="refresh"
        >
          刷新
        </button>
      </div>

      <div v-if="store.listLoading" class="card notice">加载中…</div>
      <div v-else-if="store.list.length === 0" class="card notice">
        还没有面试记录。选择上方配置开始第一场模拟面试。
      </div>
      <ul v-else class="stack list">
        <li v-for="item in store.list" :key="item.id" class="card list-item">
          <div class="list-main">
            <div class="row list-title">
              <strong>{{ item.difficultyLabel || item.difficulty }}</strong>
              <span class="tag" :class="`status-${item.status}`">
                {{ interviewStatusText(item.status) }}
              </span>
              <span class="muted small">{{ directionLabel(item.direction) }} · {{ item.questionCount }} 题</span>
            </div>
            <p class="muted meta">
              {{ item.resumeName || "未命名简历" }} · {{ formatDateTime(item.createdAt) }}
              <template v-if="item.startedAt">
                · 已用时 {{ formatElapsed(item.elapsedSeconds) }}
              </template>
            </p>
            <p v-if="item.phase" class="muted meta">当前阶段：{{ interviewPhaseText(item.phase) }}</p>
          </div>
          <div class="row list-actions">
            <RouterLink
              class="btn"
              :to="{ name: 'interview-detail', params: { id: String(item.id) } }"
            >
              {{ actionText(item.status) }}
            </RouterLink>
            <button
              class="btn btn-danger"
              type="button"
              :disabled="store.deletingId !== null"
              @click="removeInterview(item.id, item.difficultyLabel || item.difficulty, item.status)"
            >
              {{ store.deletingId === item.id ? "删除中…" : "删除" }}
            </button>
          </div>
        </li>
      </ul>
    </section>
  </section>
</template>

<style scoped>
h1 {
  font-size: 26px;
  margin: 6px 0 6px;
}

h2 {
  font-size: 17px;
  margin: 0 0 4px;
}

p {
  margin: 0;
}

.page-head p {
  font-size: 14px;
  line-height: 1.7;
  max-width: 720px;
}

.eyebrow {
  color: var(--color-accent);
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.06em;
}

.setup-card {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 22px 24px;
}

.setup-head {
  align-items: flex-start;
  display: flex;
  gap: 16px;
  justify-content: space-between;
}

.setup-head p {
  font-size: 13px;
}

.form-grid {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.field-tip {
  font-size: 12px;
  margin: 4px 0 0;
}

.empty-resume {
  align-items: flex-start;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
  min-height: 38px;
}

.text-link {
  color: var(--color-accent);
  font-size: 13px;
}

.difficulty-grid {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.difficulty-card {
  background: #fff;
  border: 1px solid var(--color-border);
  border-radius: 12px;
  color: inherit;
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 14px 16px;
  text-align: left;
  transition:
    border-color 0.15s ease,
    background 0.15s ease,
    box-shadow 0.15s ease;
}

.difficulty-card:hover {
  border-color: #b9cdf2;
}

.difficulty-card.active {
  background: var(--color-accent-soft);
  border-color: var(--color-accent);
  box-shadow: 0 0 0 2px rgba(31, 111, 235, 0.08);
}

.difficulty-top {
  align-items: center;
  display: flex;
  gap: 8px;
  justify-content: space-between;
}

.mix {
  font-size: 12px;
  line-height: 1.6;
}

.tip {
  background: #f8fafc;
  border-radius: 10px;
  font-size: 13px;
  line-height: 1.7;
  padding: 10px 12px;
}

.setup-actions {
  align-items: center;
  display: flex;
  gap: 12px;
}

.notice {
  color: var(--color-muted);
  padding: 20px;
}

.notice.error {
  color: var(--color-danger);
}

.records {
  margin-top: 6px;
}

.section-head p {
  font-size: 13px;
}

.list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.list-item {
  align-items: center;
  display: flex;
  gap: 18px;
  justify-content: space-between;
  padding: 16px 20px;
}

.list-main {
  min-width: 0;
}

.list-actions {
  flex-shrink: 0;
  gap: 8px;
}

.list-actions .btn:disabled {
  cursor: not-allowed;
}

.list-title {
  flex-wrap: wrap;
  gap: 10px;
}

.list-title strong {
  font-size: 15px;
}

.small {
  font-size: 12px;
}

.meta {
  font-size: 12px;
  margin-top: 6px;
}

.status-IN_PROGRESS {
  background: #e8f6ec;
  color: #2f7d32;
}

.status-PLAN_FAILED {
  background: #fdecec;
  color: var(--color-danger);
}

.status-FINISHED {
  background: #f1f3f6;
  color: var(--color-muted);
}

@media (max-width: 860px) {
  .difficulty-grid {
    grid-template-columns: 1fr;
  }

  .form-grid {
    grid-template-columns: 1fr;
  }

  .setup-head {
    flex-direction: column;
  }
}

@media (max-width: 720px) {
  .list-item {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
