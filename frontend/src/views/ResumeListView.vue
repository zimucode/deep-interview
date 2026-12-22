<script setup lang="ts">
import { onMounted, ref } from "vue";
import { useRouter } from "vue-router";

import { useConfirmDialogStore } from "@/stores/confirmDialog";
import { useResumeStore } from "@/stores/resumes";
import type { ResumeStatus } from "@/api/types";

const store = useResumeStore();
const confirmDialog = useConfirmDialogStore();
const router = useRouter();

const panelOpen = ref(false);
const mode = ref<"file" | "text">("file");
const selectedFile = ref<File | null>(null);
const fileName = ref("");
const textName = ref("");
const textContent = ref("");
const uploadError = ref("");

const statusText: Record<ResumeStatus, string> = {
  PARSING: "解析中",
  DRAFT: "待确认",
  READY: "可用",
  PARSE_FAILED: "解析失败",
};

const sourceText = { PDF: "PDF", DOCX: "DOCX", TEXT: "粘贴文本" } as const;

function pickFile(event: Event): void {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0] ?? null;
  selectedFile.value = file;
  uploadError.value = "";
  if (file && !fileName.value.trim()) {
    fileName.value = file.name.replace(/\.(pdf|docx)$/i, "");
  }
}

async function submitUpload(): Promise<void> {
  uploadError.value = "";
  try {
    if (mode.value === "file") {
      if (!selectedFile.value) {
        uploadError.value = "请选择要上传的 PDF 或 DOCX 文件";
        return;
      }
      const created = await store.uploadFile(selectedFile.value, fileName.value.trim() || undefined);
      panelOpen.value = false;
      selectedFile.value = null;
      fileName.value = "";
      await router.push({ name: "resume-detail", params: { id: String(created.id) } });
      return;
    }
    if (!textContent.value.trim()) {
      uploadError.value = "请粘贴简历内容";
      return;
    }
    const created = await store.createFromText(textContent.value, textName.value.trim() || undefined);
    panelOpen.value = false;
    textName.value = "";
    textContent.value = "";
    await router.push({ name: "resume-detail", params: { id: String(created.id) } });
  } catch (error) {
    uploadError.value = error instanceof Error ? error.message : "上传失败，请稍后重试";
  }
}

async function remove(id: number, name: string): Promise<void> {
  const confirmed = await confirmDialog.open({
    title: `删除「${name}」？`,
    message: "原始文件会一并清理。\n已生成的历史面试报告仍会保留，如需一并删除请到面试记录中操作。",
    confirmText: "删除",
    danger: true,
  });
  if (!confirmed) {
    return;
  }
  try {
    await store.remove(id);
  } catch {
    // 错误信息已写入 store.errorMessage
  }
}

async function duplicate(id: number): Promise<void> {
  try {
    const created = await store.createVersion(id);
    await router.push({ name: "resume-detail", params: { id: String(created.id) } });
  } catch {
    // 错误信息已写入 store.errorMessage
  }
}

function formatTime(value: string | null): string {
  if (!value) {
    return "—";
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleString("zh-CN", { hour12: false });
}

onMounted(() => {
  void store.load();
});
</script>

<template>
  <section class="stack">
    <header class="spread page-head">
      <div>
        <h1>我的简历</h1>
        <p class="muted">
          每版简历都可以直接修改；面试时选择一版可用的简历。
          <span v-if="store.quota" class="quota">已用 {{ store.quota.used }} / {{ store.quota.limit }} 份</span>
        </p>
      </div>
      <button
        class="btn btn-primary"
        type="button"
        :disabled="store.atLimit"
        :title="store.atLimit ? '简历数量已达上限，请删除不需要的版本' : undefined"
        @click="panelOpen = !panelOpen"
      >
        {{ panelOpen ? "收起上传" : "上传简历" }}
      </button>
    </header>

    <p v-if="store.atLimit" class="card notice limit-notice" role="status">
      简历数量已达上限（{{ store.quota?.limit }} 份）。删除不需要的版本后，即可继续上传或创建新版本。
    </p>

    <section v-if="panelOpen" class="card upload-panel">
      <div class="mode-switch" role="tablist" aria-label="上传方式">
        <button
          type="button"
          role="tab"
          :aria-selected="mode === 'file'"
          :class="{ active: mode === 'file' }"
          @click="mode = 'file'"
        >
          上传文件
        </button>
        <button
          type="button"
          role="tab"
          :aria-selected="mode === 'text'"
          :class="{ active: mode === 'text' }"
          @click="mode = 'text'"
        >
          粘贴文本
        </button>
      </div>

      <div v-if="mode === 'file'" class="stack">
        <div class="field">
          <label for="resume-file">简历文件</label>
          <input
            id="resume-file"
            class="input"
            type="file"
            accept=".pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            @change="pickFile"
          />
          <span class="muted hint">支持 PDF / DOCX，最大 5MB。扫描件无法提取文字，请改用「粘贴文本」。</span>
        </div>
        <div class="field">
          <label for="resume-file-name">版本名称</label>
          <input
            id="resume-file-name"
            v-model="fileName"
            class="input"
            maxlength="100"
            placeholder="例如：Java 后端-2026 春招（留空则用文件名）"
          />
        </div>
      </div>

      <div v-else class="stack">
        <div class="field">
          <label for="resume-text">简历内容</label>
          <textarea
            id="resume-text"
            v-model="textContent"
            class="input"
            rows="12"
            placeholder="把简历内容直接粘贴到这里"
          ></textarea>
        </div>
        <div class="field">
          <label for="resume-text-name">版本名称</label>
          <input
            id="resume-text-name"
            v-model="textName"
            class="input"
            maxlength="100"
            placeholder="例如：Java 后端-2026 春招"
          />
        </div>
      </div>

      <p v-if="uploadError" class="message error" role="alert">{{ uploadError }}</p>

      <div class="row">
        <button class="btn btn-primary" type="button" :disabled="store.saving" @click="submitUpload">
          {{ store.saving ? "处理中…" : mode === "file" ? "上传并创建" : "创建版本" }}
        </button>
        <button class="btn" type="button" @click="panelOpen = false">取消</button>
      </div>
    </section>

    <p v-if="store.errorMessage" class="card notice error" role="alert">{{ store.errorMessage }}</p>

    <div v-else-if="store.loading" class="card notice">加载中…</div>

    <div v-else-if="store.resumes.length === 0" class="card notice">
      还没有简历版本。点右上角「上传简历」开始，面试时就能直接选择一版可用的简历。
    </div>

    <ul v-else class="stack list">
      <li v-for="item in store.resumes" :key="item.id" class="card list-item">
        <div class="list-main">
          <div class="row list-title">
            <strong>{{ item.name }}</strong>
            <span class="tag" :class="`status-${item.status}`">{{ statusText[item.status] }}</span>
            <span class="muted source">{{ sourceText[item.sourceType] }}</span>
          </div>
          <p class="muted meta">
            更新于 {{ formatTime(item.updatedAt) }}
            <template v-if="item.parentId"> · 基于版本 #{{ item.parentId }} 派生</template>
          </p>
          <p v-if="item.status === 'PARSE_FAILED' && item.parseError" class="message error">
            {{ item.parseError }}
          </p>
        </div>
        <div class="row list-actions">
          <button class="btn" type="button" @click="router.push({ name: 'resume-detail', params: { id: String(item.id) } })">
            {{ item.editable ? "编辑" : "查看" }}
          </button>
          <button
            v-if="item.status === 'READY'"
            class="btn"
            type="button"
            :disabled="store.saving || store.atLimit"
            :title="store.atLimit ? '简历数量已达上限，请先删除不需要的版本' : undefined"
            @click="duplicate(item.id)"
          >
            复制为新版本
          </button>
          <button class="btn btn-danger" type="button" @click="remove(item.id, item.name)">删除</button>
        </div>
      </li>
    </ul>
  </section>
</template>

<style scoped>
h1 {
  font-size: 26px;
  margin: 0 0 6px;
}

p {
  margin: 0;
}

.page-head p {
  font-size: 14px;
}

.upload-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 22px 24px;
}

.mode-switch {
  background: #f1f3f6;
  border-radius: 10px;
  display: flex;
  gap: 4px;
  padding: 4px;
  width: fit-content;
}

.mode-switch button {
  background: transparent;
  border: none;
  border-radius: 8px;
  padding: 7px 18px;
}

.mode-switch button.active {
  background: #fff;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08);
  font-weight: 600;
}

.hint {
  font-size: 12px;
}

.notice {
  color: var(--color-muted);
  padding: 20px;
}

.notice.error {
  color: var(--color-danger);
}

.quota {
  font-weight: 600;
  margin-left: 6px;
  white-space: nowrap;
}

.limit-notice {
  color: #8a5a00;
}

.list {
  list-style: none;
  margin: 0;
  padding: 0;
}

.list-item {
  align-items: center;
  display: flex;
  gap: 20px;
  justify-content: space-between;
  padding: 16px 20px;
}

.list-main {
  min-width: 0;
}

.list-title {
  flex-wrap: wrap;
  gap: 10px;
}

.list-title strong {
  font-size: 15px;
}

.source {
  font-size: 12px;
}

.meta {
  font-size: 12px;
  margin-top: 6px;
}

.list-actions {
  flex-shrink: 0;
}

.status-PARSE_FAILED {
  background: #fdecec;
  color: var(--color-danger);
}

.status-READY {
  background: #e8f6ec;
  color: #2f7d32;
}

.message {
  font-size: 13px;
  margin-top: 6px;
}

.message.error {
  color: var(--color-danger);
}

@media (max-width: 720px) {
  .list-item {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
