<script setup lang="ts">
import { RouterLink } from "vue-router";

const modules = [
  {
    index: "01",
    name: "我的简历",
    to: "resumes",
    description: "上传简历、确认 AI 解析结果，长期维护多个可用版本。",
  },
  {
    index: "02",
    name: "模拟面试",
    to: "interviews",
    description: "选择方向、难度和简历，完成一场自然追问的文字模拟面试。",
  },
  {
    index: "03",
    name: "报告分析",
    to: "reports",
    description: "查看有回答证据的逐题分析、技术能力与职业素养报告。",
  },
  {
    index: "04",
    name: "个人资料",
    to: "profile",
    description: "维护显示名、个人简介和头像等基础配置。",
  },
];
</script>

<template>
  <section class="stack">
    <header>
      <span class="tag">JAVA 后端 · 文字模拟面试</span>
      <h1>把每一次模拟面试，都变成可复用的经验。</h1>
      <p class="muted">
        选择方向与难度，从“我的简历”挑选一版开始面试，结束后拿到逐题复盘与改进建议。
      </p>
    </header>

    <div class="module-grid">
      <RouterLink v-for="item in modules" :key="item.index" class="card module-card" :to="{ name: item.to }">
        <span class="module-index">{{ item.index }}</span>
        <h2>{{ item.name }}</h2>
        <p class="muted">{{ item.description }}</p>
      </RouterLink>
    </div>
  </section>
</template>

<style scoped>
h1 {
  font-size: 34px;
  letter-spacing: -0.01em;
  line-height: 1.3;
  margin: 16px 0 12px;
  max-width: 720px;
}

p {
  line-height: 1.8;
  margin: 0;
  max-width: 640px;
}

.module-grid {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  margin-top: 8px;
}

.module-card {
  padding: 22px;
  transition: transform 0.18s ease;
}

.module-card:hover {
  transform: translateY(-2px);
}

.module-index {
  color: var(--color-accent);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
}

.module-card h2 {
  font-size: 17px;
  margin: 10px 0 6px;
}

.module-card p {
  font-size: 14px;
}
</style>
