import { computed, ref } from "vue";
import { defineStore } from "pinia";

import { api } from "@/api/http";
import type { CurrentUser } from "@/api/types";

type AuthStatus = "unknown" | "authenticated" | "anonymous";

export const useAuthStore = defineStore("auth", () => {
  const user = ref<CurrentUser | null>(null);
  const status = ref<AuthStatus>("unknown");
  const loading = ref(false);

  const isAuthenticated = computed(() => status.value === "authenticated");
  const displayName = computed(() => user.value?.displayName || user.value?.email || "未登录");

  async function fetchCurrentUser(): Promise<void> {
    loading.value = true;
    try {
      user.value = await api.get<CurrentUser>("/me");
      status.value = "authenticated";
    } catch {
      user.value = null;
      status.value = "anonymous";
    } finally {
      loading.value = false;
    }
  }

  async function login(email: string, password: string): Promise<void> {
    await api.login(email, password);
    // 登录成功后重新读取 /me，同时让后端下发新的 CSRF Cookie（登录会轮换会话）。
    await fetchCurrentUser();
    if (status.value !== "authenticated") {
      throw new Error("登录失败，请重试");
    }
  }

  async function register(email: string, password: string, displayName?: string): Promise<void> {
    await api.post<CurrentUser>("/auth/register", {
      email,
      password,
      displayName: displayName?.trim() || undefined,
    });
    await login(email, password);
  }

  async function updateProfile(payload: { displayName?: string; bio?: string }): Promise<void> {
    user.value = await api.put<CurrentUser>("/me/profile", payload);
  }

  async function uploadAvatar(file: File): Promise<void> {
    const form = new FormData();
    form.append("file", file);
    user.value = await api.upload<CurrentUser>("/me/avatar", form);
  }

  async function removeAvatar(): Promise<void> {
    user.value = await api.delete<CurrentUser>("/me/avatar");
  }

  async function logout(): Promise<void> {
    try {
      await api.post("/auth/logout");
    } finally {
      user.value = null;
      status.value = "anonymous";
    }
  }

  return {
    user,
    status,
    loading,
    isAuthenticated,
    displayName,
    fetchCurrentUser,
    login,
    register,
    updateProfile,
    uploadAvatar,
    removeAvatar,
    logout,
  };
});
