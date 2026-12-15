<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from "vue";

import UserAvatar from "@/components/UserAvatar.vue";
import { useAuthStore } from "@/stores/auth";

const MAX_AVATAR_BYTES = 2 * 1024 * 1024;
const ALLOWED_AVATAR_TYPES = ["image/png", "image/jpeg", "image/webp"];

const auth = useAuthStore();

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
  if (!window.confirm("确定要恢复默认头像吗？已上传的头像会被删除。")) {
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
.info-card {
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

@media (max-width: 780px) {
  .user-grid {
    grid-template-columns: 1fr;
  }
}
</style>
