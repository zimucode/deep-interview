<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted } from "vue";

import { useConfirmDialogStore } from "@/stores/confirmDialog";

const store = useConfirmDialogStore();

const paragraphs = computed(() =>
  store.current?.options.message
    .split(/\n+/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0) ?? [],
);

function onKeydown(event: KeyboardEvent): void {
  if (!store.current) {
    return;
  }
  if (event.key === "Escape") {
    event.preventDefault();
    store.cancel();
  } else if (event.key === "Enter" && !event.defaultPrevented) {
    event.preventDefault();
    store.confirm();
  }
}

onMounted(() => {
  window.addEventListener("keydown", onKeydown);
});

onBeforeUnmount(() => {
  window.removeEventListener("keydown", onKeydown);
});
</script>

<template>
  <Teleport to="body">
    <Transition name="dialog">
      <div
        v-if="store.current"
        class="dialog-backdrop"
        @click.self="store.cancel()"
      >
        <div
          class="dialog"
          role="alertdialog"
          aria-modal="true"
          :aria-label="store.current.options.title"
        >
          <div class="dialog-mark" :class="{ danger: store.current.options.danger }" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 9v4" />
              <path d="M12 17h.01" />
              <path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0Z" />
            </svg>
          </div>
          <h2 class="dialog-title">{{ store.current.options.title }}</h2>
          <div v-if="paragraphs.length" class="dialog-body">
            <p v-for="(paragraph, index) in paragraphs" :key="index">{{ paragraph }}</p>
          </div>
          <div class="dialog-actions">
            <button class="btn" type="button" @click="store.cancel()">
              {{ store.current.options.cancelText }}
            </button>
            <button
              class="btn"
              :class="store.current.options.danger ? 'btn-danger-solid' : 'btn-primary'"
              type="button"
              @click="store.confirm()"
            >
              {{ store.current.options.confirmText }}
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.dialog-backdrop {
  align-items: center;
  backdrop-filter: blur(4px);
  background: rgba(15, 23, 42, 0.35);
  display: flex;
  inset: 0;
  justify-content: center;
  padding: 24px;
  position: fixed;
  z-index: 100;
}

.dialog {
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 16px;
  box-shadow: 0 24px 60px rgba(15, 23, 42, 0.22);
  display: flex;
  flex-direction: column;
  gap: 12px;
  max-width: 440px;
  padding: 26px 28px 22px;
  width: 100%;
}

.dialog-mark {
  align-items: center;
  background: var(--color-accent-soft);
  border-radius: 12px;
  color: var(--color-accent);
  display: flex;
  height: 40px;
  justify-content: center;
  margin-bottom: 2px;
  width: 40px;
}

.dialog-mark.danger {
  background: #fdecec;
  color: var(--color-danger);
}

.dialog-title {
  font-size: 18px;
  letter-spacing: -0.01em;
  line-height: 1.4;
  margin: 0;
}

.dialog-body {
  color: var(--color-muted);
  display: flex;
  flex-direction: column;
  font-size: 14px;
  gap: 8px;
  line-height: 1.7;
}

.dialog-body p {
  margin: 0;
}

.dialog-actions {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
  margin-top: 10px;
}

.btn {
  min-width: 88px;
}

.btn-danger-solid {
  background: var(--color-danger);
  border-color: var(--color-danger);
  color: #fff;
}

.btn-danger-solid:hover:not(:disabled) {
  background: #b93636;
  border-color: #b93636;
}

.dialog-enter-active,
.dialog-leave-active {
  transition: opacity 0.18s ease;
}

.dialog-enter-active .dialog,
.dialog-leave-active .dialog {
  transition:
    transform 0.18s ease,
    opacity 0.18s ease;
}

.dialog-enter-from,
.dialog-leave-to {
  opacity: 0;
}

.dialog-enter-from .dialog,
.dialog-leave-to .dialog {
  opacity: 0;
  transform: translateY(8px) scale(0.98);
}
</style>