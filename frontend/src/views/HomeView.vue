<script setup lang="ts">
import { computed, onMounted } from "vue";
import { RouterLink } from "vue-router";

import { useAuthStore } from "@/stores/auth";
import { useInterviewStore } from "@/stores/interviews";
import { useReportStore } from "@/stores/reports";
import { useResumeStore } from "@/stores/resumes";
import { useReviewStore } from "@/stores/review";

const authStore = useAuthStore();
const interviewStore = useInterviewStore();
const reportStore = useReportStore();
const resumeStore = useResumeStore();
const reviewStore = useReviewStore();

const steps = [
  {
    index: "01",
    name: "我的简历",
    to: "resumes",
    description: "上传简历并确认 AI 解析结果，长期维护多个可用版本。",
  },
  {
    index: "02",
    name: "模拟面试",
    to: "interviews",
    description: "选择方向、难度与简历，完成一场会自然追问的文字面试。",
  },
  {
    index: "03",
    name: "报告分析",
    to: "reports",
    description: "逐题复盘回答证据，查看技术能力与职业素养的评估。",
  },
  {
    index: "04",
    name: "专业知识",
    to: "knowledge",
    description: "岗位能力地图与掌握度复习，针对薄弱点安排下一场。",
  },
  {
    index: "05",
    name: "个人资料",
    to: "profile",
    description: "显示名、简介、头像，以及你自己的模型接入配置。",
  },
];

const displayName = computed(() => authStore.user?.displayName?.trim() || "");
const greeting = computed(() => (displayName.value ? `${displayName.value}，` : ""));

const finishedInterviews = computed(
  () => interviewStore.list.filter((item) => item.status === "FINISHED").length,
);
const succeededReports = computed(
  () => reportStore.list.filter((item) => item.status === "SUCCEEDED").length,
);

/** 知识覆盖：来自复习总览（未绑树时为 0）。 */
const coverage = computed(() => {
  let total = 0;
  let assessed = 0;
  const segments = [
    { key: "mastered", count: 0 },
    { key: "preliminary", count: 0 },
    { key: "practice", count: 0 },
    { key: "weak", count: 0 },
  ];
  for (const module of reviewStore.overview?.modules ?? []) {
    total += module.total;
    assessed += module.assessed;
    segments[0].count += module.mastered;
    segments[3].count += module.weak;
    for (const node of module.nodes) {
      if (node.level === "PRELIMINARY") {
        segments[1].count++;
      } else if (node.level === "NEEDS_PRACTICE") {
        segments[2].count++;
      }
    }
  }
  const percent = total > 0 ? Math.round((assessed / total) * 100) : 0;
  return { total, assessed, percent, segments };
});

function segmentWidth(count: number): string {
  return coverage.value.total > 0 ? `${(count / coverage.value.total) * 100}%` : "0%";
}

const metrics = computed(() => [
  { value: finishedInterviews.value, label: "已完成面试", unit: "场", to: "interviews" },
  { value: succeededReports.value, label: "生成报告", unit: "份", to: "reports" },
  { value: resumeStore.resumes.length, label: "可用简历", unit: "版", to: "resumes" },
  { value: coverage.value.percent, label: "知识覆盖", unit: "%", to: "knowledge" },
]);

onMounted(async () => {
  await Promise.allSettled([
    interviewStore.loadList(),
    reportStore.loadList(),
    resumeStore.load(),
    reviewStore.loadOverview(),
  ]);
});
</script>

<template>
  <section class="home">
    <!-- 首屏：大字排版 + 右侧状态面板 -->
    <div class="hero">
      <div class="hero-main">
        <span class="eyebrow">JAVA 后端 · 文字模拟面试</span>
        <h1>
          {{ greeting }}把每一次<br />
          模拟面试，都变成<em>可复用的经验</em>。
        </h1>
        <p class="lede">
          从简历出发，完成一场会追问、会记录证据的模拟面试；结束后拿到逐题复盘，
          并把薄弱知识点沉淀进你的能力地图。
        </p>
        <div class="actions">
          <RouterLink class="cta primary" :to="{ name: 'interviews' }">
            开始一场面试
            <span class="arrow">→</span>
          </RouterLink>
          <RouterLink class="cta" :to="{ name: 'reports' }">查看历史报告</RouterLink>
        </div>
      </div>

      <aside class="panel">
        <div class="panel-head">
          <span class="label">当前状态</span>
          <span class="dot" aria-hidden="true"></span>
        </div>
        <div class="panel-number">
          <strong>{{ finishedInterviews }}</strong>
          <span>场已完成面试</span>
        </div>
        <div class="rule"></div>
        <div class="coverage">
          <div class="spread">
            <span class="label">知识覆盖度</span>
            <span class="mono">{{ coverage.assessed }} / {{ coverage.total }}</span>
          </div>
          <div class="segments" role="img" :aria-label="`知识覆盖度 ${coverage.percent}%`">
            <span class="seg mastered" :style="{ width: segmentWidth(coverage.segments[0].count) }"></span>
            <span class="seg preliminary" :style="{ width: segmentWidth(coverage.segments[1].count) }"></span>
            <span class="seg practice" :style="{ width: segmentWidth(coverage.segments[2].count) }"></span>
            <span class="seg weak" :style="{ width: segmentWidth(coverage.segments[3].count) }"></span>
          </div>
          <div class="legend">
            <span><i class="sw mastered"></i>已掌握 {{ coverage.segments[0].count }}</span>
            <span><i class="sw preliminary"></i>初步 {{ coverage.segments[1].count }}</span>
            <span><i class="sw practice"></i>待巩固 {{ coverage.segments[2].count }}</span>
            <span><i class="sw weak"></i>薄弱 {{ coverage.segments[3].count }}</span>
          </div>
        </div>
        <RouterLink class="panel-link" :to="{ name: 'knowledge', query: { tab: 'review' } }">
          进入掌握度复习 <span class="arrow">→</span>
        </RouterLink>
      </aside>
    </div>

    <!-- 数据条：细线分隔，大数字 -->
    <nav class="metrics" aria-label="概览数据">
      <RouterLink
        v-for="metric in metrics"
        :key="metric.label"
        class="metric"
        :to="{ name: metric.to }"
      >
        <span class="value">{{ metric.value }}</span>
        <span class="unit">{{ metric.unit }}</span>
        <span class="label">{{ metric.label }}</span>
      </RouterLink>
    </nav>

    <!-- 流程索引：编号列表替代卡片 -->
    <section class="index">
      <header class="index-head">
        <span class="label">工作流</span>
        <h2>从简历到复盘，五步闭环</h2>
      </header>
      <ol class="index-list">
        <li v-for="step in steps" :key="step.index">
          <RouterLink class="index-row" :to="{ name: step.to }">
            <span class="num">{{ step.index }}</span>
            <span class="title">{{ step.name }}</span>
            <span class="desc">{{ step.description }}</span>
            <span class="arrow">→</span>
          </RouterLink>
        </li>
      </ol>
    </section>
  </section>
</template>

<style scoped>
.home {
  --hairline: color-mix(in srgb, var(--color-border) 70%, transparent);
  display: flex;
  flex-direction: column;
  gap: 56px;
  position: relative;
}

/* 背景细网格，只在首屏顶部渐隐 */
.home::before {
  background-image:
    linear-gradient(to right, rgba(31, 111, 235, 0.06) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(31, 111, 235, 0.06) 1px, transparent 1px);
  background-size: 48px 48px;
  content: "";
  height: 520px;
  inset: 0 0 auto;
  mask-image: linear-gradient(to bottom, rgba(0, 0, 0, 1), transparent);
  pointer-events: none;
  position: absolute;
  -webkit-mask-image: linear-gradient(to bottom, rgba(0, 0, 0, 1), transparent);
}

.home > * {
  position: relative;
}

.label {
  color: var(--color-muted);
  font-size: 12px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.mono,
.num,
.value {
  font-variant-numeric: tabular-nums;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.eyebrow {
  color: var(--color-accent);
  display: inline-block;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.16em;
  margin-bottom: 18px;
}

.hero {
  align-items: start;
  display: grid;
  gap: 40px;
  grid-template-columns: minmax(0, 1.5fr) minmax(300px, 1fr);
  padding-top: 24px;
}

h1 {
  font-size: clamp(34px, 4.4vw, 52px);
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.18;
  margin: 0 0 18px;
}

h1 em {
  color: var(--color-accent);
  font-style: normal;
  position: relative;
  white-space: nowrap;
  z-index: 0;
}

h1 em::after {
  background: color-mix(in srgb, var(--color-accent) 20%, transparent);
  bottom: 4px;
  content: "";
  height: 10px;
  left: -2px;
  position: absolute;
  right: -2px;
  z-index: -1;
}

.lede {
  color: var(--color-muted);
  font-size: 16px;
  line-height: 1.8;
  margin: 0 0 28px;
  max-width: 560px;
}

.actions {
  display: flex;
  gap: 12px;
}

.cta {
  align-items: center;
  border: 1px solid var(--color-border);
  border-radius: 999px;
  color: var(--color-text);
  display: inline-flex;
  font-size: 14px;
  font-weight: 500;
  gap: 8px;
  padding: 11px 22px;
  transition:
    background 0.18s ease,
    border-color 0.18s ease,
    transform 0.18s ease;
}

.cta:hover {
  border-color: var(--color-accent);
  color: var(--color-accent);
  transform: translateY(-1px);
}

.cta.primary {
  background: var(--color-text);
  border-color: var(--color-text);
  color: #fff;
}

.cta.primary:hover {
  background: var(--color-accent);
  border-color: var(--color-accent);
  color: #fff;
}

.arrow {
  transition: transform 0.18s ease;
}

.cta:hover .arrow,
.index-row:hover .arrow,
.panel-link:hover .arrow {
  transform: translateX(4px);
}

/* 右侧状态面板：细线框，不用投影卡片 */
.panel {
  border: 1px solid var(--hairline);
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 26px 28px;
  position: relative;
}

.panel::before {
  background: var(--color-text);
  content: "";
  height: 3px;
  inset: -1px auto auto -1px;
  position: absolute;
  width: 48px;
}

.panel-head {
  align-items: center;
  display: flex;
  justify-content: space-between;
}

.dot {
  background: #1e7e34;
  border-radius: 50%;
  box-shadow: 0 0 0 4px rgba(30, 126, 52, 0.15);
  height: 8px;
  width: 8px;
}

.panel-number {
  align-items: baseline;
  display: flex;
  gap: 10px;
}

.panel-number strong {
  font-size: 56px;
  font-weight: 600;
  letter-spacing: -0.03em;
  line-height: 1;
}

.panel-number span {
  color: var(--color-muted);
  font-size: 13px;
}

.rule {
  background: var(--hairline);
  height: 1px;
}

.coverage {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.segments {
  background: rgba(0, 0, 0, 0.05);
  border-radius: 999px;
  display: flex;
  height: 8px;
  overflow: hidden;
}

.seg {
  display: block;
  height: 100%;
}

.mastered {
  background: #1e7e34;
}

.preliminary {
  background: #1d5fbf;
}

.practice {
  background: #d99a1e;
}

.weak {
  background: var(--color-danger);
}

.legend {
  color: var(--color-muted);
  display: flex;
  flex-wrap: wrap;
  font-size: 12px;
  gap: 12px;
}

.legend span {
  align-items: center;
  display: inline-flex;
  gap: 5px;
}

.sw {
  border-radius: 2px;
  display: inline-block;
  height: 8px;
  width: 8px;
}

.sw.mastered {
  background: #1e7e34;
}

.sw.preliminary {
  background: #1d5fbf;
}

.sw.practice {
  background: #d99a1e;
}

.sw.weak {
  background: var(--color-danger);
}

.panel-link {
  border-top: 1px solid var(--hairline);
  color: var(--color-text);
  font-size: 13px;
  font-weight: 500;
  padding-top: 14px;
}

.panel-link:hover {
  color: var(--color-accent);
}

/* 数据条 */
.metrics {
  border-top: 1px solid var(--hairline);
  border-bottom: 1px solid var(--hairline);
  display: grid;
  grid-template-columns: repeat(4, 1fr);
}

.metric {
  border-left: 1px solid var(--hairline);
  display: grid;
  gap: 2px;
  padding: 22px 24px;
}

.metric:first-child {
  border-left: none;
}

.value {
  font-size: 34px;
  font-weight: 600;
  letter-spacing: -0.02em;
  line-height: 1.1;
}

.unit {
  color: var(--color-muted);
  font-size: 13px;
  margin-left: 4px;
}

.metric:hover .value {
  color: var(--color-accent);
}

/* 流程索引 */
.index {
  display: grid;
  gap: 24px;
  grid-template-columns: 280px 1fr;
}

.index-head {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.index-head h2 {
  font-size: 24px;
  letter-spacing: -0.01em;
  margin: 0;
}

.index-list {
  border-top: 1px solid var(--hairline);
  list-style: none;
  margin: 0;
  padding: 0;
}

.index-row {
  align-items: center;
  border-bottom: 1px solid var(--hairline);
  display: grid;
  gap: 20px;
  grid-template-columns: 40px 140px 1fr 24px;
  padding: 18px 8px;
  transition: background 0.18s ease, padding 0.18s ease;
}

.index-row:hover {
  background: rgba(31, 111, 235, 0.04);
  padding-left: 16px;
}

.num {
  color: var(--color-muted);
  font-size: 13px;
}

.index-row:hover .num {
  color: var(--color-accent);
}

.title {
  font-size: 17px;
  font-weight: 600;
}

.desc {
  color: var(--color-muted);
  font-size: 14px;
}

.index-row .arrow {
  color: var(--color-muted);
  justify-self: end;
}

.index-row:hover .arrow {
  color: var(--color-accent);
}

@media (max-width: 720px) {
  h1 em {
    white-space: normal;
  }
}

@media (max-width: 960px) {
  .hero {
    grid-template-columns: 1fr;
  }

  .metrics {
    grid-template-columns: repeat(2, 1fr);
  }

  .metric:nth-child(3) {
    border-left: none;
  }

  .metric:nth-child(n + 3) {
    border-top: 1px solid var(--hairline);
  }

  .index {
    grid-template-columns: 1fr;
  }

  .index-row {
    grid-template-columns: 40px 1fr 24px;
  }

  .desc {
    display: none;
  }
}
</style>