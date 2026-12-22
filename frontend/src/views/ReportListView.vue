<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted } from "vue";
import { RouterLink } from "vue-router";

import { useReportStore } from "@/stores/reports";
import { formatDateTime, formatElapsed } from "@/utils/interview";
import { reportStatusHint, reportStatusText } from "@/utils/report";

const store = useReportStore();

let pollTimer: number | null = null;

const items = computed(() => store.list);

function stopPoll(): void {
  if (pollTimer !== null) {
    window.clearTimeout(pollTimer);
    pollTimer = null;
  }
}

function schedulePoll(): void {
  stopPoll();
  pollTimer = window.setTimeout(async () => {
    pollTimer = null;
    await store.loadList();
    if (store.hasGenerating) {
      schedulePoll();
    }
  }, 2000);
}

onMounted(async () => {
  await store.loadList();
  if (store.hasGenerating) {
    schedulePoll();
  }
});

onBeforeUnmount(stopPoll);
</script>

<template>
  <section class="stack">
    <header>
      <h1>报告分析</h1>
      <p class="muted">
        每场面试结束后生成逐题复盘，分别呈现技术能力与沟通、职业素养。
      </p>
    </header>

    <p v-if="store.errorMessage" class="card notice error">{{ store.errorMessage }}</p>

    <p v-if="items.length === 0 && !store.listLoading" class="card notice">
      还没有可分析的面试记录。先完成一场
      <RouterLink to="/interviews">模拟面试</RouterLink>，结束后这里会出现对应的报告。
    </p>

    <p v-else-if="store.listLoading" class="card notice">正在加载报告列表…</p>

    <ul v-else class="report-list">
      <li v-for="item in items" :key="item.sessionId" class="card report-item">
        <div class="spread report-head">
          <div>
            <RouterLink class="report-title" :to="{ name: 'report-detail', params: { id: item.sessionId } }">
              {{ item.resumeName || "模拟面试" }}
            </RouterLink>
            <p class="muted small">
              {{ item.difficulty }} ·
              {{ formatDateTime(item.startedAt) }} ·
              用时 {{ formatElapsed(item.elapsedSeconds) }}
            </p>
          </div>
          <span class="tag" :class="`status-${item.status ?? 'none'}`">
            {{ reportStatusText(item.status) }}
          </span>
        </div>

        <p class="muted small hint">{{ reportStatusHint(item.status) }}</p>

        <p v-if="item.completenessNote" class="muted small completeness">
          {{ item.completenessNote }}
        </p>

        <div class="row">
          <RouterLink class="btn" :to="{ name: 'report-detail', params: { id: item.sessionId } }">
            查看报告
          </RouterLink>
          <RouterLink class="btn" :to="{ name: 'interview-detail', params: { id: item.sessionId } }">
            查看原始对话
          </RouterLink>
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

.notice {
  color: var(--color-muted);
  padding: 20px;
}

.error {
  color: var(--color-danger);
}

.report-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  list-style: none;
  margin: 0;
  padding: 0;
}

.report-item {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 18px 20px;
}

.report-title {
  font-size: 17px;
  font-weight: 600;
}

.report-title:hover {
  color: var(--color-accent);
}

.small {
  font-size: 13px;
}

.hint,
.completeness {
  line-height: 1.6;
}

.status-none,
.status-FAILED {
  background: #fdecec;
  color: var(--color-danger);
}

.status-PENDING,
.status-GENERATING {
  background: #fff6e5;
  color: #a8690b;
}
</style>
