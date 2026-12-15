<script setup lang="ts">
import { onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";

import { useAuthStore } from "@/stores/auth";

const auth = useAuthStore();
const route = useRoute();
const router = useRouter();

const mode = ref<"login" | "register">(route.query.mode === "register" ? "register" : "login");
const email = ref("");
const password = ref("");
const confirmPassword = ref("");
const displayName = ref("");
const submitting = ref(false);
const errorMessage = ref("");

function switchMode(next: "login" | "register"): void {
  mode.value = next;
  errorMessage.value = "";
}

async function onSubmit(): Promise<void> {
  errorMessage.value = "";
  if (!email.value.trim()) {
    errorMessage.value = "请输入邮箱";
    return;
  }
  if (!password.value) {
    errorMessage.value = "请输入密码";
    return;
  }
  if (mode.value === "register") {
    if (password.value.length < 8) {
      errorMessage.value = "密码长度至少为 8 位";
      return;
    }
    if (password.value !== confirmPassword.value) {
      errorMessage.value = "两次输入的密码不一致";
      return;
    }
  }

  submitting.value = true;
  try {
    if (mode.value === "register") {
      await auth.register(email.value.trim(), password.value, displayName.value);
    } else {
      await auth.login(email.value.trim(), password.value);
    }
    const redirect = typeof route.query.redirect === "string" ? route.query.redirect : "/";
    await router.replace(redirect);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : "操作失败，请稍后重试";
  } finally {
    submitting.value = false;
  }
}

onMounted(() => {
  // 登录页加载时访问一次 /me，确保 CSRF Cookie 已下发（未登录会返回 401，属正常）。
  if (auth.status !== "authenticated") {
    void auth.fetchCurrentUser();
  }
});
</script>

<template>
  <div class="login-wrap">
    <section class="card login-card">
      <span class="brand-mark">DI</span>
      <h1>DeepInterview</h1>
      <p class="muted">
        面向程序员的 AI 模拟面试练习工具。选择方向与难度，从“我的简历”挑选一版开始面试，结束后拿到逐题复盘。
      </p>

      <div class="mode-switch" role="tablist" aria-label="登录或注册">
        <button
          type="button"
          role="tab"
          :aria-selected="mode === 'login'"
          :class="{ active: mode === 'login' }"
          @click="switchMode('login')"
        >
          登录
        </button>
        <button
          type="button"
          role="tab"
          :aria-selected="mode === 'register'"
          :class="{ active: mode === 'register' }"
          @click="switchMode('register')"
        >
          注册
        </button>
      </div>

      <form class="stack" novalidate @submit.prevent="onSubmit">
        <div class="field">
          <label for="email">邮箱</label>
          <input
            id="email"
            v-model="email"
            class="input"
            type="email"
            autocomplete="email"
            placeholder="you@example.com"
            required
          />
        </div>

        <div v-if="mode === 'register'" class="field">
          <label for="display-name">显示名（可选）</label>
          <input
            id="display-name"
            v-model="displayName"
            class="input"
            type="text"
            maxlength="50"
            autocomplete="nickname"
            placeholder="用于界面显示，可以留空"
          />
        </div>

        <div class="field">
          <label for="password">密码</label>
          <input
            id="password"
            v-model="password"
            class="input"
            type="password"
            :autocomplete="mode === 'register' ? 'new-password' : 'current-password'"
            placeholder="至少 8 位"
            required
          />
        </div>

        <div v-if="mode === 'register'" class="field">
          <label for="confirm-password">确认密码</label>
          <input
            id="confirm-password"
            v-model="confirmPassword"
            class="input"
            type="password"
            autocomplete="new-password"
            placeholder="再次输入密码"
            required
          />
        </div>

        <p v-if="errorMessage" class="error-message" role="alert">{{ errorMessage }}</p>

        <button class="btn btn-primary submit-button" type="submit" :disabled="submitting">
          {{ submitting ? "请稍候…" : mode === "register" ? "注册并登录" : "登录" }}
        </button>
      </form>

      <p class="muted hint">使用邮箱和密码登录，登录状态保存在 HTTP Session 中。</p>
      <p v-if="route.query.redirect" class="muted hint">登录后将回到：{{ route.query.redirect }}</p>
    </section>
  </div>
</template>

<style scoped>
.login-wrap {
  align-items: center;
  display: flex;
  justify-content: center;
  min-height: 100vh;
  padding: 24px;
}

.login-card {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-width: 460px;
  padding: 40px;
  width: 100%;
}

.brand-mark {
  align-items: center;
  background: var(--color-text);
  border-radius: 12px;
  color: #fff;
  display: flex;
  font-size: 15px;
  font-weight: 700;
  height: 40px;
  justify-content: center;
  width: 40px;
}

h1 {
  font-size: 26px;
  margin: 0;
}

p {
  line-height: 1.7;
  margin: 0;
}

.mode-switch {
  background: #f1f3f6;
  border-radius: 10px;
  display: flex;
  gap: 4px;
  padding: 4px;
}

.mode-switch button {
  background: transparent;
  border: none;
  border-radius: 8px;
  flex: 1;
  padding: 8px 0;
}

.mode-switch button.active {
  background: #fff;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08);
  font-weight: 600;
}

.submit-button {
  margin-top: 4px;
  padding: 11px 18px;
}

.error-message {
  background: #fff2f2;
  border: 1px solid #f3c4c4;
  border-radius: 8px;
  color: var(--color-danger);
  font-size: 13px;
  padding: 8px 12px;
}

.hint {
  font-size: 13px;
}
</style>
