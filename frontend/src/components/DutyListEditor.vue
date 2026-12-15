<script setup lang="ts">
import type { ResumeDuty } from "@/api/types";

const duties = defineModel<ResumeDuty[]>({ required: true });

function add(): void {
  duties.value = [...duties.value, { title: "", detail: "" }];
}

function remove(index: number): void {
  duties.value = duties.value.filter((_, i) => i !== index);
}

function update(index: number, field: "title" | "detail", value: string): void {
  duties.value = duties.value.map((item, i) => (i === index ? { ...item, [field]: value } : item));
}
</script>

<template>
  <div class="duty-list">
    <p v-if="duties.length === 0" class="muted hint">
      还没有职责，点「添加职责」开始填写；每条包含小标题和详细说明。
    </p>

    <article v-for="(duty, index) in duties" :key="index" class="duty-card">
      <div class="duty-head">
        <span class="muted">职责 {{ index + 1 }}</span>
        <button class="btn btn-ghost" type="button" @click="remove(index)">删除</button>
      </div>
      <input
        class="input duty-title"
        :value="duty.title ?? ''"
        placeholder="小标题，如：架构设计 / 性能调优"
        aria-label="职责小标题"
        @input="update(index, 'title', ($event.target as HTMLInputElement).value)"
      />
      <textarea
        class="input"
        rows="2"
        :value="duty.detail ?? ''"
        placeholder="用一句话说明这条职责做了什么、如何做的"
        aria-label="职责说明"
        @input="update(index, 'detail', ($event.target as HTMLTextAreaElement).value)"
      ></textarea>
    </article>

    <button class="btn" type="button" @click="add">添加职责</button>
  </div>
</template>

<style scoped>
.duty-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.duty-card {
  background: #fff;
  border: 1px solid var(--color-border);
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
}

.duty-head {
  align-items: center;
  display: flex;
  justify-content: space-between;
}

.duty-title {
  font-weight: 600;
}

.btn-ghost {
  color: var(--color-muted);
  padding: 4px 8px;
}
</style>
