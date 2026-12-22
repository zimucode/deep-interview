import { createRouter, createWebHistory } from "vue-router";

import { useAuthStore } from "@/stores/auth";

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: "/",
      name: "home",
      component: () => import("@/views/HomeView.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/login",
      name: "login",
      component: () => import("@/views/LoginView.vue"),
    },
    {
      path: "/resumes",
      name: "resumes",
      component: () => import("@/views/ResumeListView.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/resumes/:id",
      name: "resume-detail",
      component: () => import("@/views/ResumeDetailView.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/interviews",
      name: "interviews",
      component: () => import("@/views/InterviewListView.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/interviews/:id",
      name: "interview-detail",
      component: () => import("@/views/InterviewDetailView.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/reports",
      name: "reports",
      component: () => import("@/views/ReportListView.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/reports/:id",
      name: "report-detail",
      component: () => import("@/views/ReportDetailView.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/knowledge",
      name: "knowledge",
      component: () => import("@/views/KnowledgeView.vue"),
      meta: { requiresAuth: true },
    },
    {
      // 旧「知识复习」页已并入知识页的掌握度复习视图，保留重定向避免旧链接失效。
      path: "/review",
      redirect: (to) => ({
        path: "/knowledge",
        query: { tab: "review", ...(to.query.node ? { node: to.query.node } : {}) },
      }),
    },
    {
      path: "/profile",
      name: "profile",
      component: () => import("@/views/ProfileView.vue"),
      meta: { requiresAuth: true },
    },
    {
      path: "/:pathMatch(.*)*",
      redirect: "/",
    },
  ],
});

router.beforeEach(async (to) => {
  const auth = useAuthStore();
  if (auth.status === "unknown") {
    await auth.fetchCurrentUser();
  }
  if (to.meta.requiresAuth && !auth.isAuthenticated) {
    return { name: "login", query: { redirect: to.fullPath } };
  }
  if (to.name === "login" && auth.isAuthenticated) {
    return { name: "home" };
  }
  return true;
});

export default router;
