<script setup lang="ts">
import { onMounted } from "vue";
import { RouterLink, useRouter } from "vue-router";

import ConfirmDialog from "@/components/ConfirmDialog.vue";
import UserAvatar from "@/components/UserAvatar.vue";
import { useAuthStore } from "@/stores/auth";

const auth = useAuthStore();
const router = useRouter();

const navItems = [
  { name: "home", label: "总览" },
  { name: "resumes", label: "我的简历" },
  { name: "interviews", label: "模拟面试" },
  { name: "reports", label: "报告分析" },
  { name: "knowledge", label: "专业知识" },
  { name: "profile", label: "用户中心" },
];

async function handleLogout(): Promise<void> {
  await auth.logout();
  await router.push({ name: "login" });
}

onMounted(() => {
  if (auth.status === "unknown") {
    void auth.fetchCurrentUser();
  }
});
</script>

<template>
  <div>
    <header class="shell-header">
      <RouterLink class="brand" :to="{ name: 'home' }">
        <span class="brand-mark">DI</span>
        <span class="brand-name">DeepInterview</span>
      </RouterLink>

      <nav class="shell-nav">
        <RouterLink v-for="item in navItems" :key="item.name" :to="{ name: item.name }">
          {{ item.label }}
        </RouterLink>
      </nav>

      <div class="row">
        <RouterLink class="user-entry" :to="{ name: 'profile' }">
          <UserAvatar :src="auth.user?.avatarUrl" :name="auth.displayName" size="sm" />
          <span class="muted user-name">{{ auth.displayName }}</span>
        </RouterLink>
        <button class="btn" type="button" @click="handleLogout">退出登录</button>
      </div>
    </header>

    <main class="page">
      <slot />
    </main>

    <ConfirmDialog />
  </div>
</template>

<style scoped>
.shell-header {
  align-items: center;
  backdrop-filter: blur(8px);
  background: rgba(255, 255, 255, 0.82);
  border-bottom: 1px solid var(--color-border);
  display: flex;
  gap: 24px;
  justify-content: space-between;
  padding: 14px 24px;
  position: sticky;
  top: 0;
  z-index: 10;
}

.brand {
  align-items: center;
  display: flex;
  gap: 10px;
}

.brand-mark {
  align-items: center;
  background: var(--color-text);
  border-radius: 10px;
  color: #fff;
  display: flex;
  font-size: 13px;
  font-weight: 700;
  height: 32px;
  justify-content: center;
  width: 32px;
}

.brand-name {
  font-weight: 600;
}

.shell-nav {
  display: flex;
  gap: 18px;
  margin-right: auto;
}

.shell-nav a {
  color: var(--color-muted);
  font-size: 14px;
  padding: 6px 2px;
}

.shell-nav a.router-link-active {
  color: var(--color-accent);
  font-weight: 600;
}

.user-entry {
  align-items: center;
  display: flex;
  gap: 8px;
}

.user-name {
  font-size: 14px;
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
