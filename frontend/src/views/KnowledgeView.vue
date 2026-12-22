<script setup lang="ts">
import { computed, onMounted, ref, watch } from "vue";
import { RouterLink, useRoute, useRouter } from "vue-router";

import type { KnowledgeNodeView, ReviewNodeBrief } from "@/api/types";
import { useReviewStore } from "@/stores/review";
import { useSkillTreeStore } from "@/stores/skillTrees";
import { formatDateTime } from "@/utils/interview";
import {
  assessmentOutcomeText,
  assessmentOutcomeTone,
  hitRateText,
  masteryLevelText,
  masteryLevelTone,
} from "@/utils/review";

const store = useSkillTreeStore();
const reviewStore = useReviewStore();
const route = useRoute();
const router = useRouter();

type Tab = "map" | "review";
const tab = ref<Tab>(route.query.tab === "review" ? "review" : "map");
const selectedTreeId = ref<number | null>(null);
const selectedModuleId = ref<number | null>(null);

const detail = computed(() => store.current);
const modules = computed(() => detail.value?.modules ?? []);
const selectedModule = computed(
  () => modules.value.find((item) => item.id === selectedModuleId.value) ?? null,
);
const attrFields = computed(() => detail.value?.schema?.attrFields ?? []);

const overview = computed(() => reviewStore.overview);
const reviewModules = computed(() => overview.value?.modules ?? []);

/** 知识地图内容按节点 ID 索引，供弹窗取别名与动态字段。 */
const nodeById = computed(() => {
  const map = new Map<number, KnowledgeNodeView>();
  for (const module of modules.value) {
    for (const node of module.nodes) {
      map.set(node.id, node);
    }
  }
  return map;
});

/** 真实掌握度：来自复习总览接口；接口未就绪时回退未考察。 */
const briefByNode = computed(() => {
  const map = new Map<number, ReviewNodeBrief>();
  const current = overview.value;
  if (current && current.treeId === selectedTreeId.value) {
    for (const module of current.modules) {
      for (const node of module.nodes) {
        map.set(node.nodeId, node);
      }
    }
  }
  return map;
});

function nodeLevel(nodeId: number): string {
  return briefByNode.value.get(nodeId)?.level ?? "UNKNOWN";
}

const totals = computed(() => {
  let total = 0;
  let assessed = 0;
  let mastered = 0;
  let weak = 0;
  let unassessed = 0;
  let practice = 0;
  let preliminary = 0;
  for (const module of reviewModules.value) {
    total += module.total;
    assessed += module.assessed;
    mastered += module.mastered;
    weak += module.weak;
    unassessed += module.unassessed;
    for (const node of module.nodes) {
      if (node.level === "NEEDS_PRACTICE") {
        practice++;
      } else if (node.level === "PRELIMINARY") {
        preliminary++;
      }
    }
  }
  const coverage = total > 0 ? Math.round((assessed / total) * 100) : 0;
  return { total, assessed, mastered, weak, unassessed, practice, preliminary, coverage };
});

function coveragePercent(module: { total: number; assessed: number }): number {
  return module.total > 0 ? Math.round((module.assessed / module.total) * 100) : 0;
}

async function selectTree(treeId: number): Promise<void> {
  selectedTreeId.value = treeId;
  selectedModuleId.value = null;
  reviewStore.closeNode();
  await Promise.all([store.loadDetail(treeId), reviewStore.loadOverview(treeId)]);
  if (modules.value.length > 0) {
    selectedModuleId.value = modules.value[0].id;
  }
}

function selectModule(moduleId: number): void {
  selectedModuleId.value = moduleId;
}

async function switchTab(next: Tab): Promise<void> {
  tab.value = next;
  await router.replace({ query: { ...route.query, tab: next } });
}

async function openNode(nodeId: number): Promise<void> {
  await reviewStore.loadNode(nodeId);
}

function closeNode(): void {
  reviewStore.closeNode();
}

/** 弹窗内容优先取知识地图（含别名），缺失时回退复习接口返回的 attrs。 */
const modalContent = computed(() => {
  const nodeId = reviewStore.nodeDetail?.nodeId;
  return nodeId != null ? (nodeById.value.get(nodeId) ?? null) : null;
});

function attrList(key: string): string[] {
  const attrs = modalContent.value?.attrs ?? reviewStore.nodeDetail?.attrs ?? {};
  const value = attrs[key];
  if (!Array.isArray(value)) {
    return [];
  }
  return value.filter((item): item is string => typeof item === "string");
}

/** 外部带 query 跳入（如报告详情「复习该知识点」）时切换视图并打开节点。 */
watch(
  () => route.query,
  async (query) => {
    const nextTab: Tab = query.tab === "review" ? "review" : "map";
    if (tab.value !== nextTab) {
      tab.value = nextTab;
    }
    const nodeParam = Number(query.node);
    if (
      Number.isFinite(nodeParam) &&
      nodeParam > 0 &&
      reviewStore.nodeDetail?.nodeId !== nodeParam
    ) {
      await openNode(nodeParam);
    }
  },
);

onMounted(async () => {
  await store.loadList();
  if (store.trees.length > 0) {
    await selectTree(store.trees[0].id);
  } else {
    await reviewStore.loadOverview();
  }
  const nodeParam = Number(route.query.node);
  if (Number.isFinite(nodeParam) && nodeParam > 0) {
    await openNode(nodeParam);
  }
});
</script>

<template>
  <section class="stack">
    <header>
      <h1>专业知识</h1>
      <p class="muted">
        岗位能力地图与掌握度复习：先看清要会什么，再根据面试证据补齐薄弱点。
        掌握度来自报告的真实证据，单场最多记「初步掌握」，两场以上独立正向证据才记「已掌握」。
      </p>
    </header>

    <p v-if="store.errorMessage || reviewStore.errorMessage" class="card notice error">
      {{ store.errorMessage || reviewStore.errorMessage }}
    </p>

    <p v-if="store.listLoading || store.detailLoading" class="card notice">正在加载知识树…</p>

    <p v-else-if="store.trees.length === 0" class="card notice">
      暂无可用的知识树。内置 Java 后端树应随迁移初始化，请检查数据库迁移是否执行。
    </p>

    <template v-else-if="detail">
      <div class="row tree-bar">
        <div class="row tree-left">
          <label v-if="store.trees.length > 1" class="row">
            <span class="muted small">知识树</span>
            <select
              class="tree-select"
              :value="selectedTreeId ?? undefined"
              @change="selectTree(Number(($event.target as HTMLSelectElement).value))"
            >
              <option v-for="tree in store.trees" :key="tree.id" :value="tree.id">
                {{ tree.name }}
              </option>
            </select>
          </label>
          <span v-else class="tag">{{ detail.name }}</span>
          <span class="muted small">
            {{ modules.length }} 个模块 ·
            {{ modules.reduce((sum, m) => sum + m.nodes.length, 0) }} 个知识点
          </span>
        </div>
        <div class="tab-bar" role="tablist">
          <button
            type="button"
            role="tab"
            :aria-selected="tab === 'map'"
            :class="{ active: tab === 'map' }"
            @click="switchTab('map')"
          >
            知识地图
          </button>
          <button
            type="button"
            role="tab"
            :aria-selected="tab === 'review'"
            :class="{ active: tab === 'review' }"
            @click="switchTab('review')"
          >
            掌握度复习
          </button>
        </div>
      </div>

      <!-- 知识地图：模块侧边栏 + 节点内容浏览 -->
      <div v-if="tab === 'map'" class="knowledge-layout">
        <aside class="card module-panel">
          <button
            v-for="module in modules"
            :key="module.id"
            type="button"
            class="module-item"
            :class="{ active: module.id === selectedModuleId }"
            @click="selectModule(module.id)"
          >
            <span>{{ module.name }}</span>
            <span class="muted small">{{ module.nodes.length }}</span>
          </button>
        </aside>

        <div v-if="selectedModule" class="card node-panel">
          <header class="spread node-head">
            <h2>{{ selectedModule.name }}</h2>
            <span class="muted small">{{ selectedModule.code }}</span>
          </header>

          <ul class="node-list">
            <li v-for="node in selectedModule.nodes" :key="node.id" class="node-item">
              <button type="button" class="node-row" @click="openNode(node.id)">
                <span class="node-name">{{ node.name }}</span>
                <span class="tag" :class="`level-${masteryLevelTone(nodeLevel(node.id))}`">
                  {{ masteryLevelText(nodeLevel(node.id)) }}
                </span>
              </button>
            </li>
          </ul>
        </div>
      </div>

      <!-- 掌握度复习：覆盖度统计 + 模块卡片网格 -->
      <template v-else>
        <p v-if="reviewStore.overviewLoading" class="card notice">正在加载复习总览…</p>
        <template v-else-if="overview && overview.treeId">
          <section class="card stats-card">
            <div class="spread">
              <h2>覆盖度 {{ totals.coverage }}%</h2>
              <span class="muted small">已考察 {{ totals.assessed }} / {{ totals.total }}</span>
            </div>
            <div class="coverage-bar" role="img" :aria-label="`覆盖度 ${totals.coverage}%`">
              <div class="coverage-fill" :style="{ width: `${totals.coverage}%` }"></div>
            </div>
            <div class="row stats-row">
              <span class="tag level-mastered">已掌握 {{ totals.mastered }}</span>
              <span class="tag level-preliminary">初步掌握 {{ totals.preliminary }}</span>
              <span class="tag level-practice">待巩固 {{ totals.practice }}</span>
              <span class="tag level-weak">薄弱 {{ totals.weak }}</span>
              <span class="tag level-unknown">未考察 {{ totals.unassessed }}</span>
            </div>
            <p class="muted small">未考察不等于不会，只是还没有证据；薄弱与待巩固建议优先安排模拟面试。</p>
          </section>

          <div class="module-grid">
            <section v-for="module in reviewModules" :key="module.categoryId" class="card module-card">
              <div class="spread">
                <h3>{{ module.name }}</h3>
                <span class="muted small">{{ coveragePercent(module) }}%</span>
              </div>
              <div class="coverage-bar thin">
                <div class="coverage-fill" :style="{ width: `${coveragePercent(module)}%` }"></div>
              </div>
              <p class="muted small">
                已掌握 {{ module.mastered }} · 薄弱 {{ module.weak }} · 未考察 {{ module.unassessed }}
              </p>
              <ul class="node-list">
                <li v-for="node in module.nodes" :key="node.nodeId" class="node-item">
                  <button type="button" class="node-row" @click="openNode(node.nodeId)">
                    <span class="node-name">{{ node.name }}</span>
                    <span class="tag" :class="`level-${masteryLevelTone(node.level)}`">
                      {{ masteryLevelText(node.level) }}
                    </span>
                  </button>
                </li>
              </ul>
            </section>
          </div>
        </template>
      </template>
    </template>

    <!-- 统一节点弹窗：内容 + 掌握度 + 证据来源 -->
    <div
      v-if="reviewStore.nodeDetail || reviewStore.nodeLoading || reviewStore.nodeError"
      class="modal-backdrop"
      @click.self="closeNode"
    >
      <div class="card node-modal" role="dialog" aria-modal="true">
        <div class="spread">
          <h2>{{ reviewStore.nodeDetail?.name ?? modalContent?.name ?? "知识点" }}</h2>
          <button class="btn btn-small" type="button" @click="closeNode">关闭</button>
        </div>

        <p v-if="reviewStore.nodeLoading" class="muted">正在加载节点详情…</p>
        <p v-else-if="reviewStore.nodeError" class="error">{{ reviewStore.nodeError }}</p>

        <template v-else-if="reviewStore.nodeDetail">
          <div class="row node-meta">
            <span
              class="tag"
              :class="`level-${masteryLevelTone(reviewStore.nodeDetail.mastery.level)}`"
            >
              {{ masteryLevelText(reviewStore.nodeDetail.mastery.level) }}
            </span>
            <span class="muted small">{{ reviewStore.nodeDetail.code }}</span>
            <span class="muted small">
              {{ reviewStore.nodeDetail.mastery.sessionCount }} 场面试 ·
              {{ reviewStore.nodeDetail.mastery.evidenceCount }} 题证据
            </span>
          </div>

          <p v-if="modalContent && modalContent.aliases.length > 0" class="muted small">
            别名：{{ modalContent.aliases.join("、") }}
          </p>

          <template v-for="field in attrFields" :key="field.key">
            <div v-if="attrList(field.key).length > 0" class="attr-block">
              <p class="attr-label">{{ field.label }}</p>
              <ul class="attr-list">
                <li v-for="(point, index) in attrList(field.key)" :key="index">{{ point }}</li>
              </ul>
            </div>
          </template>

          <div class="attr-block">
            <p class="attr-label">证据来源</p>
            <p v-if="!reviewStore.nodeDetail.sources.length" class="muted small">
              还没有面试证据。创建一场绑定该知识树的模拟面试并完成报告后，这里会记录每场的表现。
            </p>
            <article
              v-for="(source, index) in reviewStore.nodeDetail.sources"
              :key="index"
              class="source"
            >
              <div class="spread">
                <span class="tag" :class="`level-${assessmentOutcomeTone(source.outcome)}`">
                  {{ assessmentOutcomeText(source.outcome) }}
                </span>
                <span class="muted small">
                  命中率 {{ hitRateText(source.rubricHitRate) }} · {{ formatDateTime(source.createdAt) }}
                </span>
              </div>
              <ul v-if="source.gaps.length" class="attr-list">
                <li v-for="(gap, gapIndex) in source.gaps" :key="gapIndex">遗漏：{{ gap }}</li>
              </ul>
              <ul v-if="source.evidence.length" class="evidence">
                <li v-for="(item, evidenceIndex) in source.evidence" :key="evidenceIndex">
                  <span class="muted small">第 {{ item.turnSeq }} 轮</span>
                  <q>{{ item.quote }}</q>
                </li>
              </ul>
              <RouterLink
                class="btn btn-small"
                :to="{ name: 'report-detail', params: { id: source.sessionId } }"
              >
                查看该场报告
              </RouterLink>
            </article>
          </div>
        </template>
      </div>
    </div>
  </section>
</template>

<style scoped>
h1 {
  font-size: 26px;
  margin: 0 0 6px;
}

h2 {
  font-size: 18px;
  margin: 0;
}

h3 {
  font-size: 15px;
  margin: 0;
}

p {
  margin: 0;
}

.notice {
  color: var(--color-muted);
  padding: 20px;
}

.error {
  color: var(--color-danger);
}

.small {
  font-size: 13px;
}

.tree-bar {
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  justify-content: space-between;
}

.tree-left {
  align-items: center;
  gap: 12px;
}

.tree-select {
  border: 1px solid var(--color-border);
  border-radius: 8px;
  font-size: 14px;
  padding: 6px 10px;
}

.tab-bar {
  background: rgba(0, 0, 0, 0.04);
  border-radius: 10px;
  display: flex;
  gap: 4px;
  padding: 4px;
}

.tab-bar button {
  background: none;
  border: none;
  border-radius: 8px;
  color: var(--color-muted);
  cursor: pointer;
  font-size: 14px;
  padding: 6px 14px;
}

.tab-bar button.active {
  background: #fff;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.12);
  color: var(--color-text);
  font-weight: 600;
}

.knowledge-layout {
  align-items: start;
  display: grid;
  gap: 16px;
  grid-template-columns: 240px 1fr;
}

.module-panel {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px;
}

.module-item {
  align-items: center;
  background: none;
  border: none;
  border-radius: 8px;
  cursor: pointer;
  display: flex;
  font-size: 14px;
  justify-content: space-between;
  padding: 9px 12px;
  text-align: left;
}

.module-item:hover {
  background: rgba(0, 0, 0, 0.04);
}

.module-item.active {
  background: var(--color-accent);
  color: #fff;
}

.module-item.active .muted {
  color: rgba(255, 255, 255, 0.8);
}

.node-panel {
  padding: 18px 20px;
}

.node-head {
  align-items: baseline;
  margin-bottom: 12px;
}

.node-list {
  display: flex;
  flex-direction: column;
  list-style: none;
  margin: 0;
  padding: 0;
}

.node-item {
  border-top: 1px solid var(--color-border);
}

.node-item:first-child {
  border-top: none;
}

.node-row {
  align-items: center;
  background: none;
  border: none;
  cursor: pointer;
  display: flex;
  font-size: 14px;
  gap: 10px;
  justify-content: space-between;
  padding: 11px 4px;
  text-align: left;
  width: 100%;
}

.node-row:hover .node-name {
  color: var(--color-accent);
}

.node-name {
  font-weight: 500;
}

.stats-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 18px 20px;
}

.coverage-bar {
  background: rgba(0, 0, 0, 0.06);
  border-radius: 999px;
  height: 10px;
  overflow: hidden;
}

.coverage-bar.thin {
  height: 6px;
}

.coverage-fill {
  background: var(--color-accent);
  height: 100%;
}

.stats-row {
  flex-wrap: wrap;
  gap: 8px;
}

.module-grid {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
}

.module-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 16px 18px;
}

.level-unknown {
  background: rgba(0, 0, 0, 0.05);
  color: var(--color-muted);
}

.level-weak {
  background: #fdecec;
  color: var(--color-danger);
}

.level-practice {
  background: #fff6e5;
  color: #a8690b;
}

.level-preliminary {
  background: #e8f1fd;
  color: #1d5fbf;
}

.level-mastered {
  background: #e6f4ea;
  color: #1e7e34;
}

.modal-backdrop {
  align-items: center;
  background: rgba(0, 0, 0, 0.35);
  display: flex;
  inset: 0;
  justify-content: center;
  padding: 24px;
  position: fixed;
  z-index: 40;
}

.node-modal {
  display: flex;
  flex-direction: column;
  gap: 12px;
  max-height: 82vh;
  max-width: 640px;
  overflow-y: auto;
  padding: 20px 22px;
  width: 100%;
}

.node-meta {
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.attr-block {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.attr-label {
  font-size: 13px;
  font-weight: 600;
}

.attr-list {
  font-size: 14px;
  line-height: 1.7;
  margin: 0;
  padding-left: 20px;
}

.source {
  border-top: 1px solid var(--color-border);
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-top: 10px;
}

.evidence {
  color: var(--color-muted);
  display: flex;
  flex-direction: column;
  font-size: 13px;
  gap: 4px;
  margin: 0;
  padding-left: 20px;
}

@media (max-width: 860px) {
  .knowledge-layout {
    grid-template-columns: 1fr;
  }
}
</style>
