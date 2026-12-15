<script setup lang="ts">
import { ref } from "vue";

const props = withDefaults(
  defineProps<{
    modelValue: string[];
    placeholder?: string;
    addLabel?: string;
    rows?: number;
  }>(),
  { placeholder: "", addLabel: "添加一条", rows: 3 },
);

const emit = defineEmits<{ "update:modelValue": [string[]] }>();

const draft = ref("");

function update(next: string[]): void {
  emit("update:modelValue", next);
}

function add(): void {
  const value = draft.value.trim();
  if (!value) {
    return;
  }
  update([...props.modelValue, value]);
  draft.value = "";
}

function removeAt(index: number): void {
  update(props.modelValue.filter((_, i) => i !== index));
}

function updateAt(index: number, value: string): void {
  const next = [...props.modelValue];
  next[index] = value;
  update(next);
}
</script>

<template>
  <div class="string-list">
    <div v-for="(item, index) in modelValue" :key="index" class="string-row">
      <input
        class="input"
        :value="item"
        :placeholder="placeholder"
        @input="updateAt(index, ($event.target as HTMLInputElement).value)"
      />
      <button class="btn btn-ghost" type="button" title="删除" @click="removeAt(index)">×</button>
    </div>

    <div class="string-row">
      <input
        v-model="draft"
        class="input"
        :placeholder="placeholder"
        @keydown.enter.prevent="add"
      />
      <button class="btn" type="button" :disabled="!draft.trim()" @click="add">{{ addLabel }}</button>
    </div>
  </div>
</template>

<style scoped>
.string-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.string-row {
  align-items: center;
  display: flex;
  gap: 8px;
}

.string-row .input {
  flex: 1;
}

.btn-ghost {
  color: var(--color-muted);
  padding: 6px 10px;
}
</style>
