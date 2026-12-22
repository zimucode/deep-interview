<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";

import ResumeContentEditor from "@/components/ResumeContentEditor.vue";
import { useConfirmDialogStore } from "@/stores/confirmDialog";
import { useResumeStore } from "@/stores/resumes";
import type { ResumeContent, ResumeStatus } from "@/api/types";
import { sectionCategoryText } from "@/api/sections";
import { mergeResumeContent } from "@/utils/resumeContent";

const store = useResumeStore();
const confirmDialog = useConfirmDialogStore();
const route = useRoute();
const router = useRouter();

const statusText: Record<ResumeStatus, string> = {
  PARSING: "解析中",
  DRAFT: "待确认",
  READY: "可用",
  PARSE_FAILED: "解析失败",
};

const name = ref("");
const draft = ref<ResumeContent | null>(null);
const notice = ref("");
const errorMessage = ref("");
const prefilledSections = ref<Set<number>>(new Set());

const resumeId = computed(() => Number(route.params.id));
const isReady = computed(() => store.current?.status === "READY");
const canEdit = computed(() => store.current?.editable ?? false);
const isParsing = computed(() => store.current?.status === "PARSING");
const canAiParse = computed(() => canEdit.value && Boolean(store.current?.rawText?.trim()));

let pollTimer: number | null = null;
let previousStatus: ResumeStatus | null = null;

function stopPolling(): void {
  if (pollTimer !== null) {
    window.clearTimeout(pollTimer);
    pollTimer = null;
  }
}

function schedulePoll(): void {
  stopPolling();
  pollTimer = window.setTimeout(async () => {
    try {
      await store.loadOne(resumeId.value);
    } finally {
      if (store.current?.status === "PARSING") {
        schedulePoll();
      }
    }
  }, 2000);
}

// 只要处于解析中就开始轮询；解析结束后停止并给出提示。
watch(
  () => store.current?.status,
  (status) => {
    const wasParsing = previousStatus === "PARSING";
    previousStatus = status ?? null;
    if (status === "PARSING") {
      schedulePoll();
      return;
    }
    stopPolling();
    if (wasParsing && status === "DRAFT") {
      notice.value = "AI 解析完成，请核对后保存并确认";
    }
  },
  { immediate: true },
);

async function runAiParse(): Promise<void> {
  const message =
    store.current?.status === "READY"
      ? "AI 会重新分析简历原文并改写当前内容；解析完成后版本会回到「待确认」，需要重新确认才能用于面试。"
      : "AI 会重新分析简历原文并改写当前草稿，你已填写的内容可能被覆盖。";
  const ok = await confirmDialog.open({
    title: "重新用 AI 解析这份简历？",
    message,
    confirmText: "开始解析",
  });
  if (!ok) {
    return;
  }
  notice.value = "";
  errorMessage.value = "";
  try {
    await store.startParse(resumeId.value);
    if (store.current?.status !== "PARSING") {
      stopPolling();
    }
  } catch {
    // 错误信息已写入 store.errorMessage
  }
}

onBeforeUnmount(stopPolling);

watch(
  () => store.current,
  (value) => {
    if (!value) {
      return;
    }
    name.value = value.name;
    draft.value = structuredClone(toRawContent(value.draft));
  },
);

function toRawContent(content: ResumeContent): ResumeContent {
  return {
    schemaVersion: content.schemaVersion,
    name: content.name ?? null,
    phone: content.phone ?? null,
    email: content.email ?? null,
    birthDate: content.birthDate ?? null,
    location: content.location ?? null,
    educations: (content.educations ?? []).map((item) => ({
      school: item.school ?? null,
      major: item.major ?? null,
      period: item.period ?? null,
      degree: item.degree ?? null,
    })),
    workExperiences: (content.workExperiences ?? []).map((item) => ({
      company: item.company ?? null,
      position: item.position ?? null,
      startDate: item.startDate ?? null,
      endDate: item.endDate ?? null,
      type: item.type || "FULL_TIME",
      description: item.description ?? null,
    })),
    projects: (content.projects ?? []).map((project) => ({
      name: project.name ?? null,
      role: project.role ?? null,
      period: project.period ?? null,
      techStack: [...(project.techStack ?? [])],
      duties: (project.duties ?? []).map((duty) => ({
        title: duty.title ?? "",
        detail: duty.detail ?? "",
      })),
      achievements: (project.achievements ?? []).map((item) => ({ ...item })),
    })),
    skills: [...(content.skills ?? [])],
    certificates: (content.certificates ?? []).map((item) => ({
      name: item.name ?? null,
      date: item.date ?? null,
      description: item.description ?? null,
    })),
    summary: content.summary ?? null,
    followupCandidates: (content.followupCandidates ?? []).map((item) => ({ ...item })),
  };
}

async function saveDraft(): Promise<void> {
  if (!draft.value) {
    return;
  }
  const wasReady = store.current?.status === "READY";
  notice.value = "";
  errorMessage.value = "";
  try {
    await store.saveDraft(resumeId.value, name.value.trim(), draft.value);
    notice.value = wasReady ? "修改已保存，这版简历仍可用于面试" : "草稿已保存";
  } catch {
    // 错误信息已写入 store.errorMessage
  }
}

async function confirmResume(): Promise<void> {
  notice.value = "";
  errorMessage.value = "";
  try {
    await store.confirm(resumeId.value);
    notice.value = "已确认保存，这版简历现在可用于面试";
  } catch {
    // 错误信息已写入 store.errorMessage
  }
}

async function createVersion(): Promise<void> {
  const confirmed = await confirmDialog.open({
    title: "基于这一版复制新版本？",
    message: "副本会以「待确认」状态创建，可单独修改。",
    confirmText: "创建副本",
  });
  if (!confirmed) {
    return;
  }
  try {
    const created = await store.createVersion(resumeId.value);
    await router.push({ name: "resume-detail", params: { id: String(created.id) } });
  } catch {
    // 错误信息已写入 store.errorMessage
  }
}

async function applySection(sectionIndex: number): Promise<void> {
  if (!draft.value) {
    return;
 }
  notice.value = "";
  errorMessage.value = "";
  try {
    const fragment = await store.prefillSection(resumeId.value, sectionIndex);
    draft.value = mergeResumeContent(draft.value, fragment);
    prefilledSections.value = new Set([...prefilledSections.value, sectionIndex]);
    notice.value = "已填入表单，请核对后再保存";
  } catch {
    // 错误信息已写入 store.errorMessage
  }
}

async function applyAllSections(): Promise<void> {
  const sections = store.current?.sections ?? [];
  for (const section of sections) {
    if (section.category === "OTHER" || prefilledSections.value.has(section.index)) {
      continue;
    }
    await applySection(section.index);
  }
}

async function remove(): Promise<void> {
  const confirmed = await confirmDialog.open({
    title: "删除这一版简历？",
    message: "原始文件会一并清理。\n已生成的历史面试报告仍会保留。",
    confirmText: "删除",
    danger: true,
  });
  if (!confirmed) {
    return;
  }
  try {
    await store.remove(resumeId.value);
    await router.push({ name: "resumes" });
  } catch {
    // 错误信息已写入 store.errorMessage
  }
}

onMounted(() => {
  void store.loadOne(resumeId.value);
  void store.loadQuota();
});
</script>

<template>
  <section class="stack">
    <header class="spread page-head">
      <div class="head-left">
        <button class="btn btn-ghost" type="button" @click="router.push({ name: 'resumes' })">← 返回</button>
        <div>
          <div class="row title-row">
            <h1>{{ store.current?.name ?? "简历详情" }}</h1>
            <span v-if="store.current" class="tag" :class="`status-${store.current.status}`">
              {{ statusText[store.current.status] }}
            </span>
          </div>
          <p class="muted">
            <template v-if="store.current?.sourceType === 'PDF'">来源：PDF 文件</template>
            <template v-else-if="store.current?.sourceType === 'DOCX'">来源：DOCX 文件</template>
            <template v-else>来源：粘贴文本</template>
            <template v-if="store.current?.parentId"> · 基于版本 #{{ store.current.parentId }} 派生</template>
          </p>
        </div>
      </div>

      <div class="row actions">
        <button
          v-if="isReady"
          class="btn"
          type="button"
          :disabled="store.saving || store.atLimit"
          :title="store.atLimit ? '简历数量已达上限，请先删除不需要的版本' : undefined"
          @click="createVersion"
        >
          复制为新版本
        </button>
        <button class="btn btn-danger" type="button" :disabled="store.saving" @click="remove">删除</button>
      </div>
    </header>

    <p v-if="store.errorMessage" class="card notice error" role="alert">{{ store.errorMessage }}</p>

    <div v-else-if="store.loading" class="card notice">加载中…</div>

    <div v-else-if="!store.current" class="card notice">简历不存在，或已被删除。</div>

    <template v-else>
      <p v-if="store.current.status === 'PARSE_FAILED' && store.current.parseError" class="card notice error">
        {{ store.current.parseError }}
        <span class="muted">你可以直接在右侧手动填写内容，然后保存并确认。</span>
      </p>

      <div v-if="isParsing" class="card parsing-panel" role="status">
        <span class="spinner" aria-hidden="true"></span>
        <div>
          <strong>AI 正在解析简历…</strong>
          <p class="muted">模型会读取章节内容并生成结构化草稿，通常需要十几秒。页面会自动刷新结果。</p>
        </div>
      </div>

      <p v-if="isReady && canEdit" class="card notice ready-note" role="status">
        这版简历已确认可用，仍可直接修改。保存后新内容立即生效；已开始的面试使用当时的简历快照，不受影响。
      </p>

      <template v-if="canEdit && !isParsing">
        <section class="card edit-head">
          <div class="field name-field">
            <label for="resume-name">版本名称</label>
            <input
              id="resume-name"
              v-model="name"
              class="input"
              maxlength="100"
              placeholder="例如：Java 后端-2026 春招"
            />
          </div>
          <div class="row">
            <button
              v-if="canAiParse"
              class="btn"
              type="button"
              :disabled="store.saving || isParsing"
              @click="runAiParse"
            >
              AI 解析
            </button>
            <button v-if="!isReady" class="btn" type="button" :disabled="store.saving" @click="saveDraft">
              保存草稿
            </button>
            <button v-if="isReady" class="btn btn-primary" type="button" :disabled="store.saving" @click="saveDraft">
              保存修改
            </button>
            <button v-if="!isReady" class="btn btn-primary" type="button" :disabled="store.saving" @click="confirmResume">
              确认保存
            </button>
            <span v-if="notice" class="message success" role="status">{{ notice }}</span>
          </div>
        </section>

        <section v-if="store.current.sections.length" class="card sections-panel">
          <div class="block-head">
            <div>
              <h2>识别到的章节</h2>
              <p class="muted">
                从原文里自动切出了 {{ store.current.sections.length }} 个章节，可以按需填入右侧表单。
              </p>
            </div>
            <button class="btn" type="button" :disabled="store.saving" @click="applyAllSections">
              全部填入
            </button>
          </div>

          <ul class="section-list">
            <li v-for="section in store.current.sections" :key="section.index" class="section-item">
              <div class="section-meta">
                <span class="tag" :class="`cat-${section.category}`">
                  {{ sectionCategoryText[section.category] }}
                </span>
                <strong>{{ section.heading || "（未命名章节）" }}</strong>
                <span class="muted section-hint">
                  {{ section.lines.length }} 行
                </span>
              </div>
              <button class="btn" type="button" :disabled="store.saving" @click="applySection(section.index)">
                {{ prefilledSections.has(section.index) ? "重新填入" : "填入表单" }}
              </button>
            </li>
          </ul>
        </section>

        <div class="editor-grid">
          <section class="card raw-panel">
            <h2>简历原文</h2>
            <p class="muted">上传文件提取出的文字，只读。右侧内容请对照这里填写。</p>
            <pre class="raw-text">{{ store.current.rawText ?? "（没有原文，可能上传的是纯文本版本）" }}</pre>
          </section>

          <section class="card form-panel">
            <h2>结构化内容</h2>
            <p class="muted">
              这些内容会用于生成面试题目。填得越具体，面试问题越贴近你的真实经历。
            </p>
            <ResumeContentEditor v-if="draft" v-model="draft" />
          </section>
        </div>
      </template>
    </template>
  </section>
</template>

<style scoped>
h1 {
  font-size: 22px;
  margin: 0;
}

h2 {
  font-size: 16px;
  margin: 0 0 4px;
}

p {
  margin: 0;
}

.page-head p {
  font-size: 13px;
}

.head-left {
  align-items: center;
  display: flex;
  gap: 14px;
  min-width: 0;
}

.title-row {
  flex-wrap: wrap;
  gap: 10px;
}

.btn-ghost {
  border-color: transparent;
  color: var(--color-muted);
  padding: 6px 10px;
}

.actions {
  flex-shrink: 0;
}

.notice {
  color: var(--color-muted);
  padding: 18px 20px;
}

.notice.error {
  color: var(--color-danger);
}

.edit-head {
  align-items: flex-end;
  display: flex;
  gap: 20px;
  justify-content: space-between;
  padding: 18px 22px;
}

.name-field {
  max-width: 420px;
  width: 100%;
}

.editor-grid {
  align-items: start;
  display: grid;
  gap: 20px;
  grid-template-columns: minmax(0, 380px) minmax(0, 1fr);
}

.sections-panel {
  padding: 18px 22px;
}

.parsing-panel {
  align-items: center;
  display: flex;
  gap: 16px;
  padding: 20px 22px;
}

.parsing-panel p {
  font-size: 13px;
  margin-top: 4px;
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

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.block-head {
  align-items: flex-start;
  display: flex;
  gap: 16px;
  justify-content: space-between;
}

.section-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  list-style: none;
  margin: 14px 0 0;
  padding: 0;
}

.section-item {
  align-items: center;
  border-top: 1px solid var(--color-border);
  display: flex;
  gap: 16px;
  justify-content: space-between;
  padding: 10px 0;
}

.section-meta {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  min-width: 0;
}

.section-hint {
  font-size: 12px;
}

.cat-OTHER {
  background: #f1f3f6;
  color: var(--color-muted);
}

.raw-panel,
.form-panel {
  padding: 20px 22px;
}

.raw-panel p,
.form-panel p {
  font-size: 13px;
}

.raw-text {
  background: #f8fafc;
  border: 1px solid var(--color-border);
  border-radius: 10px;
  font-family: ui-monospace, "SFMono-Regular", "Cascadia Mono", Consolas, monospace;
  font-size: 12px;
  line-height: 1.7;
  margin: 12px 0 0;
  max-height: 68vh;
  overflow: auto;
  padding: 14px;
  white-space: pre-wrap;
  word-break: break-word;
}

.ready-note {
  color: #2f5d3a;
  padding: 16px 20px;
}

.message {
  font-size: 13px;
}

.message.success {
  color: #2f7d32;
}

@media (max-width: 900px) {
  .editor-grid {
    grid-template-columns: 1fr;
  }

  .edit-head {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
