<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { RouterLink, useRoute, useRouter } from "vue-router";

import { useReportStore } from "@/stores/reports";
import { formatDateTime, formatElapsed, interviewEndReasonText } from "@/utils/interview";
import { reportScoreText, reportStatusHint, reportStatusText } from "@/utils/report";
import { assessmentOutcomeText, assessmentOutcomeTone, hitRateText } from "@/utils/review";

const store = useReportStore();
const route = useRoute();
const router = useRouter();

let pollTimer: number | null = null;

const sessionId = computed(() => Number(route.params.id));
const detail = computed(() => {
  const value = store.current;
  return value && value.sessionId === sessionId.value ? value : null;
});
const content = computed(() => detail.value?.content ?? null);
const isGenerating = computed(
  () => detail.value?.status === "PENDING" || detail.value?.status === "GENERATING",
);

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
    await store.loadOne(sessionId.value, true);
    if (isGenerating.value) {
      schedulePoll();
    }
  }, 2000);
}

watch(
  () => detail.value?.status,
  (status) => {
    if (status === "PENDING" || status === "GENERATING") {
      schedulePoll();
    } else {
      stopPoll();
    }
  },
  { immediate: true },
);

onMounted(async () => {
  await store.loadOne(sessionId.value);
});

onBeforeUnmount(stopPoll);

async function retry(): Promise<void> {
  await store.retry(sessionId.value);
  schedulePoll();
}

function goBack(): void {
  void router.push({ name: "reports" });
}
</script>

<template>
  <section class="stack">
    <div class="spread">
      <h1>面试分析报告</h1>
      <RouterLink class="btn" :to="{ name: 'reports' }">返回报告列表</RouterLink>
    </div>

    <p v-if="store.errorMessage" class="card notice error">{{ store.errorMessage }}</p>

    <p v-if="!detail && store.detailLoading" class="card notice">正在加载报告…</p>

    <template v-else-if="detail">
      <section class="card head-card">
        <div class="spread">
          <div>
            <h2>{{ detail.resumeName || "模拟面试" }}</h2>
            <p class="muted small">
              {{ detail.difficulty }} ·
              {{ formatDateTime(detail.startedAt) }} ·
              用时 {{ formatElapsed(detail.elapsedSeconds) }} ·
              {{ interviewEndReasonText(detail.endReason) }}
            </p>
          </div>
          <span class="tag" :class="`status-${detail.status}`">
            {{ reportStatusText(detail.status) }}
          </span>
        </div>
        <p class="muted small hint">{{ reportStatusHint(detail.status) }}</p>
        <p v-if="detail.completenessNote" class="muted small completeness">
          完整性说明：{{ detail.completenessNote }}
        </p>
        <div v-if="detail.status === 'FAILED'" class="row">
          <button class="btn btn-primary" type="button" :disabled="store.retrying" @click="retry">
            {{ store.retrying ? "正在重新生成…" : "重新生成报告" }}
          </button>
          <RouterLink class="btn" :to="{ name: 'interview-detail', params: { id: detail.sessionId } }">
            查看原始对话
          </RouterLink>
        </div>
      </section>

      <section v-if="isGenerating" class="card notice">
        报告正在生成，生成完成后本页会自动刷新。生成期间也可以先去查看
        <RouterLink :to="{ name: 'interview-detail', params: { id: detail.sessionId } }">原始对话</RouterLink>。
      </section>

      <template v-else-if="content">
        <section v-if="content.summary" class="card block">
          <h3>整体表现</h3>
          <p class="paragraph">{{ content.summary }}</p>
        </section>

        <section class="card block">
          <h3>技术能力</h3>
          <p class="muted small">
            技术维度按 1~5 分呈现；没有可核验的回答证据时显示「暂无法判断」，不会强行给分。
          </p>
          <article v-for="item in content.technical" :key="item.dimension" class="dimension">
            <div class="spread">
              <strong>{{ item.dimension }}</strong>
              <span class="score" :class="{ unknown: item.score === null }">
                {{ reportScoreText(item.score) }}
              </span>
            </div>
            <p v-if="item.description" class="paragraph">{{ item.description }}</p>
            <ul v-if="item.evidence.length" class="evidence">
              <li v-for="(item2, index) in item.evidence" :key="index">
                <span class="muted small">第 {{ item2.turnSeq }} 轮</span>
                <q>{{ item2.quote }}</q>
              </li>
            </ul>
          </article>
          <p v-if="!content.technical.length" class="muted small">本次没有足够材料评价技术能力。</p>
        </section>

        <section class="card block">
          <h3>沟通与职业素养</h3>
          <p class="muted small">
            只记录对话中出现的具体行为；需要至少两条来自不同轮次的证据，否则显示「证据不足，暂无法判断」。
          </p>
          <article v-for="item in content.softSkills" :key="item.dimension" class="dimension">
            <strong>{{ item.dimension }}</strong>
            <p v-if="item.observation" class="paragraph">{{ item.observation }}</p>
            <ul v-if="item.evidence.length" class="evidence">
              <li v-for="(item2, index) in item.evidence" :key="index">
                <span class="muted small">第 {{ item2.turnSeq }} 轮</span>
                <q>{{ item2.quote }}</q>
              </li>
            </ul>
          </article>
          <p v-if="!content.softSkills.length" class="muted small">本次没有足够材料评价沟通与职业素养。</p>
        </section>

        <section v-if="content.improvements.length" class="card block">
          <h3>优先改进项</h3>
          <article v-for="(item, index) in content.improvements" :key="index" class="dimension">
            <strong>{{ item.title }}</strong>
            <p v-if="item.suggestion" class="paragraph">{{ item.suggestion }}</p>
          </article>
        </section>

        <section v-if="content.perQuestion.length" class="card block">
          <h3>逐题分析</h3>
          <article v-for="item in content.perQuestion" :key="item.planItemSeq" class="dimension">
            <strong>第 {{ item.planItemSeq }} 题</strong>
            <p v-if="item.question" class="paragraph">{{ item.question }}</p>
            <p v-if="item.answerSummary" class="paragraph muted">回答摘要：{{ item.answerSummary }}</p>

            <template v-if="item.strengths.length">
              <p class="label">做得好的地方</p>
              <ul class="plain">
                <li v-for="(text, index) in item.strengths" :key="index">{{ text }}</li>
              </ul>
            </template>

            <template v-if="item.gaps.length">
              <p class="label">遗漏或错误</p>
              <ul class="plain">
                <li v-for="(text, index) in item.gaps" :key="index">{{ text }}</li>
              </ul>
            </template>

            <template v-if="item.logicIssues.length">
              <p class="label">逻辑或证据问题</p>
              <ul class="plain">
                <li v-for="(text, index) in item.logicIssues" :key="index">{{ text }}</li>
              </ul>
            </template>

            <p v-if="item.improvement" class="label">改进建议：{{ item.improvement }}</p>

            <ul v-if="item.evidence.length" class="evidence">
              <li v-for="(item2, index) in item.evidence" :key="index">
                <span class="muted small">第 {{ item2.turnSeq }} 轮</span>
                <q>{{ item2.quote }}</q>
              </li>
            </ul>
          </article>
        </section>

        <section v-if="detail.knowledge.length" class="card block">
          <h3>知识掌握情况</h3>
          <p class="muted small">
            本场面试在绑定知识树上的逐题证据。掌握度需要多场积累：单场最多记「初步掌握」，
            累计表现可到
            <RouterLink :to="{ name: 'knowledge', query: { tab: 'review' } }">掌握度复习</RouterLink>
            查看。
          </p>
          <article
            v-for="item in detail.knowledge"
            :key="`${item.knowledgeNodeId}-${item.planItemSeq ?? 0}`"
            class="dimension"
          >
            <div class="spread">
              <strong>{{ item.nodeName }}</strong>
              <span class="tag" :class="`level-${assessmentOutcomeTone(item.outcome)}`">
                {{ assessmentOutcomeText(item.outcome) }}
              </span>
            </div>
            <p class="muted small">
              第 {{ item.planItemSeq }} 题 · 评分点命中率 {{ hitRateText(item.rubricHitRate) }}
              <template v-if="item.followupCount > 0"> · 追问 {{ item.followupCount }} 次</template>
              <template v-if="item.hintUsed"> · 用过提示（不计入掌握度）</template>
            </p>
            <template v-if="item.gaps.length">
              <p class="label">遗漏评分点</p>
              <ul class="plain">
                <li v-for="(gap, index) in item.gaps" :key="index">{{ gap }}</li>
              </ul>
            </template>
            <ul v-if="item.evidence.length" class="evidence">
              <li v-for="(item2, index) in item.evidence" :key="index">
                <span class="muted small">第 {{ item2.turnSeq }} 轮</span>
                <q>{{ item2.quote }}</q>
              </li>
            </ul>
            <RouterLink
              class="btn btn-small"
              :to="{ name: 'knowledge', query: { tab: 'review', node: item.knowledgeNodeId } }"
            >
              复习该知识点
            </RouterLink>
          </article>
        </section>

        <p class="muted small disclaimer">
          AI 模拟面试报告仅用于练习参考，不代表真实招聘结论，也不包含录用概率等结论。
        </p>
      </template>
    </template>
  </section>
</template>

<style scoped>
h1 {
  font-size: 24px;
  margin: 0;
}

h2 {
  font-size: 18px;
  margin: 0 0 4px;
}

h3 {
  font-size: 16px;
  margin: 0 0 8px;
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

.head-card,
.block {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 20px;
}

.small {
  font-size: 13px;
}

.hint,
.completeness {
  line-height: 1.6;
}

.paragraph {
  line-height: 1.75;
}

.dimension {
  border-top: 1px solid var(--color-border);
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-top: 12px;
}

.dimension:first-of-type {
  border-top: none;
  padding-top: 0;
}

.label {
  font-size: 13px;
  font-weight: 600;
  margin-top: 4px;
}

.score {
  color: var(--color-accent);
  font-weight: 600;
}

.score.unknown {
  color: var(--color-muted);
  font-weight: 500;
}

.plain,
.evidence {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin: 0;
  padding-left: 20px;
}

.evidence {
  color: var(--color-muted);
  font-size: 13px;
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

.disclaimer {
  line-height: 1.6;
}
</style>
