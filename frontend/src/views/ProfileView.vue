<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from "vue";

import type { AiProviderConfig } from "@/api/types";
import UserAvatar from "@/components/UserAvatar.vue";
import { AI_PROVIDER_PRESETS, aiProviderName, findAiProviderPreset } from "@/constants/aiProviders";
import { useAiProviderStore } from "@/stores/aiProvider";
import { useAuthStore } from "@/stores/auth";
import { useConfirmDialogStore } from "@/stores/confirmDialog";

const MAX_AVATAR_BYTES = 2 * 1024 * 1024;
const ALLOWED_AVATAR_TYPES = ["image/png", "image/jpeg", "image/webp"];

const auth = useAuthStore();
const providerStore = useAiProviderStore();
const confirmDialog = useConfirmDialogStore();

const displayName = ref("");
const bio = ref("");
const saving = ref(false);
const saveMessage = ref("");
const saveError = ref("");

const fileInput = ref<HTMLInputElement | null>(null);
const pendingFile = ref<File | null>(null);
const pendingPreview = ref<string | null>(null);
const avatarBusy = ref(false);
const avatarMessage = ref("");
const avatarError = ref("");

const avatarSrc = computed(() => pendingPreview.value ?? auth.user?.avatarUrl ?? null);
const avatarName = computed(() => auth.user?.displayName || auth.user?.email || "用户");

const providerModalOpen = ref(false);
const editingProvider = ref<string | null>(null);
const providerFormError = ref("");
const testAfterSave = ref(true);
const providerForm = reactive({
  provider: "DEEPSEEK",
  baseUrl: "",
  model: "",
  apiKey: "",
});

const providerCards = computed(() =>
  AI_PROVIDER_PRESETS.map((preset) => ({
    preset,
    config: providerStore.configOf(preset.code),
  })),
);
const providerBusy = computed(() => providerStore.saving || providerStore.busyProvider !== null);

watch(
  () => auth.user?.id,
  () => {
    displayName.value = auth.user?.displayName ?? "";
    bio.value = auth.user?.bio ?? "";
  },
  { immediate: true },
);

function revokePendingPreview(): void {
  if (pendingPreview.value) {
    URL.revokeObjectURL(pendingPreview.value);
  }
  pendingPreview.value = null;
  pendingFile.value = null;
}

/** 卡片状态徽标：已接入＝保存且最近测试通过；无配置＝未接入；其余＝待验证。 */
function providerBadge(config: AiProviderConfig | undefined): {
  text: string;
  tone: "none" | "connected" | "pending";
} {
  if (!config) {
    return { text: "未接入", tone: "none" };
  }
  if (config.status === "CONNECTED") {
    return { text: "已接入", tone: "connected" };
  }
  return { text: "待验证", tone: "pending" };
}

function formatProviderTime(value: string | null): string {
  if (!value) {
    return "";
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString("zh-CN", { hour12: false });
}

function openAddProvider(preferredCode?: string): void {
  providerStore.clearError();
  providerFormError.value = "";
  editingProvider.value = null;
  let code = preferredCode;
  if (!code) {
    const firstUnconfigured = AI_PROVIDER_PRESETS.find(
      (preset) => !providerStore.configOf(preset.code),
    );
    code = firstUnconfigured?.code ?? "DEEPSEEK";
  }
  const preset = findAiProviderPreset(code) ?? findAiProviderPreset("DEEPSEEK");
  if (!preset) {
    return;
  }
  providerForm.provider = preset.code;
  providerForm.baseUrl = preset.defaultBaseUrl;
  providerForm.model = "";
  providerForm.apiKey = "";
  testAfterSave.value = true;
  providerModalOpen.value = true;
}

function openEditProvider(code: string): void {
  const config = providerStore.configOf(code);
  if (!config) {
    return;
  }
  providerStore.clearError();
  providerFormError.value = "";
  editingProvider.value = code;
  providerForm.provider = code;
  providerForm.baseUrl = config.baseUrl;
  providerForm.model = config.model;
  // API Key 永不回显：编辑弹窗里输入框始终为空，留空即沿用已保存的 Key。
  providerForm.apiKey = "";
  testAfterSave.value = false;
  providerModalOpen.value = true;
}

function closeProviderModal(): void {
  if (providerStore.saving) {
    return;
  }
  providerModalOpen.value = false;
  providerForm.apiKey = "";
  providerFormError.value = "";
}

function onProviderChange(): void {
  if (editingProvider.value) {
    return;
  }
  const preset = findAiProviderPreset(providerForm.provider);
  providerForm.baseUrl = preset?.defaultBaseUrl ?? "";
}

async function submitProviderForm(): Promise<void> {
  if (providerStore.saving) {
    return;
  }
  providerFormError.value = "";
  const provider = providerForm.provider;
  const baseUrl = providerForm.baseUrl.trim();
  const model = providerForm.model.trim();
  const apiKey = providerForm.apiKey.trim();
  if (!baseUrl) {
    providerFormError.value = "请填写 Base URL";
    return;
  }
  if (!/^https?:\/\//i.test(baseUrl)) {
    providerFormError.value = "Base URL 必须以 http:// 或 https:// 开头";
    return;
  }
  if (!model) {
    providerFormError.value = "请填写模型名";
    return;
  }
  if (!editingProvider.value && !apiKey) {
    providerFormError.value = "新建配置时请填写 API Key";
    return;
  }
  const saved = await providerStore.save(provider, { baseUrl, model, apiKey });
  if (!saved) {
    providerFormError.value = providerStore.errorMessage || "保存模型配置失败";
    return;
  }
  providerModalOpen.value = false;
  providerForm.apiKey = "";
  if (testAfterSave.value) {
    await providerStore.test(provider);
  }
}

async function testProvider(code: string): Promise<void> {
  await providerStore.test(code);
}

async function activateProvider(code: string): Promise<void> {
  await providerStore.activate(code);
}

async function removeProvider(code: string): Promise<void> {
  const config = providerStore.configOf(code);
  if (!config) {
    return;
  }
  const prompt = config.isActive
    ? `这是当前默认供应商，删除后会自动顺延到最近更新的一条配置（如果有）。已保存的 API Key 会一并删除。`
    : "已保存的 API Key 会一并删除。";
  if (!(await confirmDialog.open({
    title: `删除 ${aiProviderName(code)} 的模型配置？`,
    message: prompt,
    confirmText: "删除",
    danger: true,
  }))) {
    return;
  }
  await providerStore.remove(code);
}

function clearPending(): void {
  revokePendingPreview();
  if (fileInput.value) {
    fileInput.value.value = "";
  }
}

function openFilePicker(): void {
  avatarError.value = "";
  avatarMessage.value = "";
  fileInput.value?.click();
}

function onFileChange(event: Event): void {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  avatarError.value = "";
  avatarMessage.value = "";
  if (!file) {
    return;
  }
  const extensionLooksValid = /\.(png|jpe?g|webp)$/i.test(file.name);
  const typeLooksValid =
    ALLOWED_AVATAR_TYPES.includes(file.type) || (file.type === "" && extensionLooksValid);
  if (!typeLooksValid) {
    clearPending();
    avatarError.value = "仅支持 PNG、JPG、WebP 格式的图片";
    return;
  }
  if (file.size > MAX_AVATAR_BYTES) {
    clearPending();
    avatarError.value = "头像大小不能超过 2MB";
    return;
  }
  // 保留已选文件，先本地预览，用户确认后再真正上传。
  revokePendingPreview();
  pendingFile.value = file;
  pendingPreview.value = URL.createObjectURL(file);
}

function cancelPending(): void {
  clearPending();
  avatarError.value = "";
}

async function confirmAvatarUpload(): Promise<void> {
  if (!pendingFile.value || avatarBusy.value) {
    return;
  }
  avatarBusy.value = true;
  avatarError.value = "";
  avatarMessage.value = "";
  try {
    await auth.uploadAvatar(pendingFile.value);
    clearPending();
    avatarMessage.value = "头像已更新";
  } catch (error) {
    avatarError.value = error instanceof Error ? error.message : "头像上传失败，请稍后重试";
  } finally {
    avatarBusy.value = false;
  }
}

async function restoreDefaultAvatar(): Promise<void> {
  if (!auth.user?.usingCustomAvatar || avatarBusy.value) {
    return;
  }
  if (!(await confirmDialog.open({
    title: "恢复默认头像？",
    message: "已上传的头像会被删除。",
    confirmText: "恢复默认",
  }))) {
    return;
  }
  avatarBusy.value = true;
  avatarError.value = "";
  avatarMessage.value = "";
  try {
    await auth.removeAvatar();
    avatarMessage.value = "已恢复默认头像";
  } catch (error) {
    avatarError.value = error instanceof Error ? error.message : "恢复默认头像失败，请稍后重试";
  } finally {
    avatarBusy.value = false;
  }
}

async function saveProfile(): Promise<void> {
  saving.value = true;
  saveMessage.value = "";
  saveError.value = "";
  try {
    await auth.updateProfile({ displayName: displayName.value, bio: bio.value });
    displayName.value = auth.user?.displayName ?? "";
    bio.value = auth.user?.bio ?? "";
    saveMessage.value = "资料已保存";
  } catch (error) {
    saveError.value = error instanceof Error ? error.message : "保存失败，请稍后重试";
  } finally {
    saving.value = false;
  }
}

onMounted(() => {
  void providerStore.load();
});

onBeforeUnmount(() => {
  revokePendingPreview();
});
</script>

<template>
  <section class="user-center stack">
    <header class="page-head">
      <h1>账号与个人资料</h1>
      <p class="muted">管理你的头像、显示名和个人简介，这些信息会用于面试练习界面。</p>
    </header>

    <div class="user-grid">
      <aside class="card profile-card stack">
        <div class="avatar-area">
          <UserAvatar :src="avatarSrc" :name="avatarName" size="lg" />
          <span v-if="pendingFile" class="preview-badge">新头像预览 · 未保存</span>
        </div>

        <div class="identity">
          <h2>{{ auth.user?.displayName || auth.user?.email }}</h2>
          <p class="muted">{{ auth.user?.email }}</p>
        </div>

        <input
          ref="fileInput"
          class="visually-hidden"
          type="file"
          accept="image/png,image/jpeg,image/webp"
          aria-label="选择头像图片"
          @change="onFileChange"
        />

        <template v-if="pendingFile">
          <p class="file-name muted">
            {{ pendingFile.name }} · {{ Math.max(1, Math.round(pendingFile.size / 1024)) }} KB
          </p>
          <div class="avatar-actions">
            <button class="btn btn-primary" type="button" :disabled="avatarBusy" @click="confirmAvatarUpload">
              {{ avatarBusy ? "上传中…" : "确认上传" }}
            </button>
            <button class="btn" type="button" :disabled="avatarBusy" @click="cancelPending">取消</button>
          </div>
        </template>
        <template v-else>
          <div class="avatar-actions">
            <button class="btn" type="button" :disabled="avatarBusy" @click="openFilePicker">更换头像</button>
            <button
              v-if="auth.user?.usingCustomAvatar"
              class="btn btn-danger"
              type="button"
              :disabled="avatarBusy"
              @click="restoreDefaultAvatar"
            >
              恢复默认
            </button>
          </div>
          <p class="muted hint">支持 PNG、JPG、WebP，大小不超过 2MB。选择后可先预览再确认上传。</p>
        </template>

        <p v-if="avatarError" class="message error" role="alert">{{ avatarError }}</p>
        <p v-if="avatarMessage" class="message success" role="status">{{ avatarMessage }}</p>
      </aside>

      <div class="stack content-cards">
        <section class="card form-card">
          <div class="card-heading">
            <h2>基本资料</h2>
            <p class="muted">显示名留空时界面会显示你的登录邮箱。</p>
          </div>

          <form class="stack" novalidate @submit.prevent="saveProfile">
            <div class="field">
              <label for="display-name">显示名</label>
              <input
                id="display-name"
                v-model="displayName"
                class="input"
                maxlength="50"
                placeholder="例如：小明"
              />
              <span class="counter muted">{{ displayName.length }} / 50</span>
            </div>

            <div class="field">
              <label for="bio">个人简介</label>
              <textarea
                id="bio"
                v-model="bio"
                class="input"
                rows="4"
                maxlength="500"
                placeholder="简单介绍一下自己，可选"
              ></textarea>
              <span class="counter muted">{{ bio.length }} / 500</span>
            </div>

            <div class="row">
              <button class="btn btn-primary" type="submit" :disabled="saving">
                {{ saving ? "保存中…" : "保存资料" }}
              </button>
              <span v-if="saveMessage" class="message success" role="status">{{ saveMessage }}</span>
              <span v-if="saveError" class="message error" role="alert">{{ saveError }}</span>
            </div>
          </form>
        </section>

        <section class="card info-card">
          <div class="card-heading">
            <h2>账号信息</h2>
            <p class="muted">当前登录账号与登录状态。</p>
          </div>
          <dl class="info-list">
            <div>
              <dt>登录邮箱</dt>
              <dd>{{ auth.user?.email }}</dd>
            </div>
            <div>
              <dt>登录方式</dt>
              <dd>邮箱 + 密码</dd>
            </div>
            <div>
              <dt>登录状态</dt>
              <dd class="online"><span class="status-dot" aria-hidden="true"></span>已登录</dd>
            </div>
          </dl>
        </section>

        <section class="card provider-section" aria-labelledby="model-access-title">
          <div class="provider-section-head">
            <div class="card-heading">
              <h2 id="model-access-title">模型接入</h2>
              <p class="muted">
                配置自己的模型供应商，用于简历解析、模拟面试与报告生成。API Key 加密保存，永不回显。
              </p>
            </div>
            <button class="btn btn-primary" type="button" @click="openAddProvider()">添加模型</button>
          </div>

          <p v-if="providerStore.errorMessage" class="message error" role="alert">
            {{ providerStore.errorMessage }}
          </p>
          <p v-if="providerStore.noticeMessage" class="message success" role="status">
            {{ providerStore.noticeMessage }}
          </p>
          <p v-if="providerStore.loading && !providerStore.list.length" class="muted small">
            正在加载模型接入配置…
          </p>

          <div class="provider-grid">
            <article v-for="card in providerCards" :key="card.preset.code" class="provider-card">
              <div class="provider-head">
                <span
                  class="provider-logo"
                  :style="{ backgroundColor: card.preset.color }"
                  aria-hidden="true"
                >
                  {{ card.preset.initial }}
                </span>
                <div class="provider-title">
                  <div class="provider-name-line">
                    <strong>{{ card.preset.name }}</strong>
                    <span v-if="card.config?.isActive" class="provider-badge provider-badge-default">
                      默认
                    </span>
                  </div>
                  <span class="muted small">{{ card.preset.code }}</span>
                </div>
                <span
                  class="provider-badge"
                  :class="`provider-badge-${providerBadge(card.config).tone}`"
                >
                  {{ providerBadge(card.config).text }}
                </span>
              </div>

              <template v-if="card.config">
                <p class="provider-url" :title="card.config.baseUrl">{{ card.config.baseUrl }}</p>
                <p class="muted small provider-model">模型：{{ card.config.model }}</p>
                <p class="muted small provider-meta">
                  API Key 已加密保存
                  <template v-if="card.config.lastTestedAt">
                    · 最近测试 {{ formatProviderTime(card.config.lastTestedAt) }}
                  </template>
                </p>
              </template>
              <p v-else class="muted small provider-empty">尚未配置，接入后即可使用。</p>

              <div class="provider-actions">
                <template v-if="card.config">
                  <button
                    class="btn btn-small"
                    type="button"
                    :disabled="providerBusy"
                    @click="openEditProvider(card.preset.code)"
                  >
                    编辑
                  </button>
                  <button
                    class="btn btn-small"
                    type="button"
                    :disabled="providerBusy"
                    @click="testProvider(card.preset.code)"
                  >
                    {{ providerStore.busyProvider === card.preset.code ? "测试中…" : "测试连接" }}
                  </button>
                  <button
                    class="btn btn-small"
                    type="button"
                    :disabled="providerBusy || card.config.isActive"
                    @click="activateProvider(card.preset.code)"
                  >
                    {{ card.config.isActive ? "已是默认" : "设为默认" }}
                  </button>
                  <button
                    class="btn btn-small btn-danger"
                    type="button"
                    :disabled="providerBusy"
                    @click="removeProvider(card.preset.code)"
                  >
                    删除
                  </button>
                </template>
                <button
                  v-else
                  class="btn btn-small btn-primary"
                  type="button"
                  :disabled="providerBusy"
                  @click="openAddProvider(card.preset.code)"
                >
                  接入
                </button>
              </div>

              <p
                v-if="providerStore.testResults[card.preset.code]"
                class="provider-test"
                :class="providerStore.testResults[card.preset.code]?.success ? 'success' : 'error'"
              >
                {{ providerStore.testResults[card.preset.code]?.message }}
              </p>
            </article>
          </div>
        </section>
      </div>
    </div>

    <div v-if="providerModalOpen" class="modal-backdrop" @click.self="closeProviderModal">
      <div
        class="provider-modal card"
        role="dialog"
        aria-modal="true"
        aria-labelledby="provider-modal-title"
      >
        <div class="provider-modal-head">
          <div>
            <h2 id="provider-modal-title">
              {{ editingProvider ? `编辑 ${aiProviderName(editingProvider)}` : "添加模型" }}
            </h2>
            <p class="muted small">API Key 只用于你的个人配置，加密保存且不会回显。</p>
          </div>
          <button
            class="modal-close"
            type="button"
            aria-label="关闭"
            :disabled="providerStore.saving"
            @click="closeProviderModal"
          >
            ×
          </button>
        </div>

        <form class="stack" novalidate @submit.prevent="submitProviderForm">
          <div class="field">
            <label for="provider-code">供应商</label>
            <select
              id="provider-code"
              v-model="providerForm.provider"
              class="input"
              :disabled="editingProvider !== null"
              @change="onProviderChange"
            >
              <option v-for="preset in AI_PROVIDER_PRESETS" :key="preset.code" :value="preset.code">
                {{ preset.name }}
              </option>
            </select>
          </div>

          <div class="field">
            <label for="provider-base-url">Base URL</label>
            <input
              id="provider-base-url"
              v-model="providerForm.baseUrl"
              class="input"
              maxlength="500"
              placeholder="例如：https://api.example.com/v1"
              autocomplete="off"
              spellcheck="false"
            />
            <span class="muted small">
              预置供应商已带出默认地址，可按需修改；MIMO 与自定义提供商需要手动填写。
            </span>
          </div>

          <div class="field">
            <label for="provider-model">模型名</label>
            <input
              id="provider-model"
              v-model="providerForm.model"
              class="input"
              maxlength="100"
              placeholder="例如：deepseek-chat"
              autocomplete="off"
              spellcheck="false"
            />
          </div>

          <div class="field">
            <label for="provider-api-key">API Key</label>
            <input
              id="provider-api-key"
              v-model="providerForm.apiKey"
              class="input"
              type="password"
              maxlength="4096"
              autocomplete="new-password"
              spellcheck="false"
              :placeholder="editingProvider ? '留空则保留已保存的 Key' : '请输入 API Key'"
            />
            <span class="muted small">
              {{
                editingProvider
                  ? "已保存的 Key 不会回显；留空则保留已保存的 Key。"
                  : "Key 会加密保存，保存后不会在页面上显示。"
              }}
            </span>
          </div>

          <label class="provider-check">
            <input v-model="testAfterSave" type="checkbox" />
            <span>保存后立即测试连接</span>
          </label>

          <p v-if="providerFormError" class="message error" role="alert">{{ providerFormError }}</p>

          <div class="provider-modal-actions">
            <button
              class="btn"
              type="button"
              :disabled="providerStore.saving"
              @click="closeProviderModal"
            >
              取消
            </button>
            <button class="btn btn-primary" type="submit" :disabled="providerStore.saving">
              {{ providerStore.saving ? "保存中…" : "保存配置" }}
            </button>
          </div>
        </form>
      </div>
    </div>
  </section>
</template>

<style scoped>
.page-head h1 {
  font-size: 30px;
  letter-spacing: -0.01em;
  margin: 12px 0 8px;
}

.page-head p {
  margin: 0;
}

.user-grid {
  align-items: start;
  display: grid;
  gap: 20px;
  grid-template-columns: 300px minmax(0, 1fr);
}

.profile-card {
  align-items: center;
  padding: 30px 24px;
  text-align: center;
}

.avatar-area {
  align-items: center;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.preview-badge {
  background: var(--color-accent-soft);
  border-radius: 999px;
  color: var(--color-accent);
  font-size: 12px;
  padding: 3px 10px;
}

.identity h2 {
  font-size: 20px;
  margin: 0 0 4px;
  overflow-wrap: anywhere;
}

.identity p {
  font-size: 13px;
  margin: 0;
  overflow-wrap: anywhere;
}

.file-name {
  font-size: 12px;
  margin: 0;
  overflow-wrap: anywhere;
}

.avatar-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: center;
}

.hint {
  font-size: 12px;
  line-height: 1.7;
  margin: 0;
}

.visually-hidden {
  border: 0;
  clip: rect(0 0 0 0);
  height: 1px;
  margin: -1px;
  overflow: hidden;
  padding: 0;
  position: absolute;
  white-space: nowrap;
  width: 1px;
}

.form-card,
.info-card,
.provider-section {
  padding: 24px 26px;
}

.card-heading {
  margin-bottom: 18px;
}

.card-heading h2 {
  font-size: 18px;
  margin: 0 0 4px;
}

.card-heading p {
  font-size: 13px;
  margin: 0;
}

.counter {
  align-self: flex-end;
  font-size: 12px;
}

.info-list {
  display: grid;
  gap: 14px;
  margin: 0;
}

.info-list > div {
  align-items: center;
  display: flex;
  gap: 16px;
  justify-content: space-between;
}

.info-list dt {
  color: var(--color-muted);
  font-size: 13px;
}

.info-list dd {
  font-size: 14px;
  font-weight: 500;
  margin: 0;
  overflow-wrap: anywhere;
  text-align: right;
}

.online {
  align-items: center;
  display: inline-flex;
  gap: 6px;
}

.status-dot {
  background: #2f9e44;
  border-radius: 999px;
  display: inline-block;
  height: 8px;
  width: 8px;
}

.message {
  font-size: 13px;
  margin: 0;
}

.message.error {
  color: var(--color-danger);
}

.message.success {
  color: #2f7d32;
}

.provider-section-head {
  align-items: flex-start;
  display: flex;
  gap: 16px;
  justify-content: space-between;
  margin-bottom: 16px;
}

.provider-section-head .card-heading {
  margin-bottom: 0;
}

.provider-section .small,
.provider-modal .small {
  font-size: 12px;
}

.provider-grid {
  display: grid;
  gap: 14px;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  margin-top: 14px;
}

.provider-card {
  border: 1px solid var(--color-border);
  border-radius: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 214px;
  padding: 16px;
}

.provider-head {
  align-items: flex-start;
  display: flex;
  gap: 10px;
}

.provider-logo {
  align-items: center;
  border-radius: 10px;
  color: #fff;
  display: inline-flex;
  flex: 0 0 auto;
  font-size: 16px;
  font-weight: 700;
  height: 36px;
  justify-content: center;
  width: 36px;
}

.provider-title {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.provider-name-line {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.provider-name-line strong {
  font-size: 14px;
  line-height: 1.4;
}

.provider-badge {
  border-radius: 999px;
  font-size: 11px;
  line-height: 1.6;
  padding: 2px 8px;
  white-space: nowrap;
}

.provider-badge-connected {
  background: #e7f7ed;
  color: #267a43;
}

.provider-badge-pending {
  background: #fff5e5;
  color: #a15c00;
}

.provider-badge-none {
  background: #eef1f5;
  color: #64707f;
}

.provider-badge-default {
  background: var(--color-accent-soft);
  color: var(--color-accent);
}

.provider-url {
  color: #35506d;
  font-size: 12px;
  line-height: 1.55;
  margin: 0;
  overflow-wrap: anywhere;
  word-break: break-all;
}

.provider-model {
  margin: 0;
  overflow-wrap: anywhere;
}

.provider-meta {
  line-height: 1.6;
  margin: 0;
}

.provider-empty {
  line-height: 1.7;
  margin: 0;
}

.provider-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: auto;
}

.btn-small {
  font-size: 12px;
  padding: 6px 10px;
}

.provider-test {
  font-size: 12px;
  line-height: 1.55;
  margin: 0;
  overflow-wrap: anywhere;
}

.provider-test.success {
  color: #2f7d32;
}

.provider-test.error {
  color: var(--color-danger);
}

.modal-backdrop {
  align-items: center;
  background: rgba(15, 23, 42, 0.45);
  display: flex;
  inset: 0;
  justify-content: center;
  overflow-y: auto;
  padding: 24px;
  position: fixed;
  z-index: 60;
}

.provider-modal {
  max-height: calc(100vh - 48px);
  max-width: 560px;
  overflow-y: auto;
  padding: 24px 26px;
  width: 100%;
}

.provider-modal-head {
  align-items: flex-start;
  display: flex;
  gap: 16px;
  justify-content: space-between;
  margin-bottom: 18px;
}

.provider-modal-head h2 {
  font-size: 20px;
  margin: 0 0 4px;
}

.provider-modal-head p {
  margin: 0;
}

.modal-close {
  background: transparent;
  border: 0;
  color: var(--color-muted);
  font-size: 24px;
  line-height: 1;
  padding: 0 4px;
}

.modal-close:hover:not(:disabled) {
  color: var(--color-text);
}

.provider-modal-actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
}

.provider-check {
  align-items: center;
  color: var(--color-text);
  display: flex;
  font-size: 13px;
  gap: 8px;
}

.provider-check input {
  accent-color: var(--color-accent);
  height: 16px;
  width: 16px;
}

@media (max-width: 780px) {
  .user-grid {
    grid-template-columns: 1fr;
  }

  .provider-section-head {
    flex-direction: column;
  }
}
</style>
