<script setup lang="ts">
import { computed, ref, watch } from "vue";

const props = withDefaults(
  defineProps<{
    src?: string | null;
    name?: string | null;
    size?: "sm" | "md" | "lg";
  }>(),
  { src: null, name: "", size: "sm" },
);

const failed = ref(false);

watch(
  () => props.src,
  () => {
    failed.value = false;
  },
);

const initial = computed(() => {
  const value = (props.name || "U").trim();
  return value ? Array.from(value)[0].toUpperCase() : "U";
});
</script>

<template>
  <img
    v-if="src && !failed"
    class="user-avatar"
    :class="`size-${size}`"
    :src="src"
    :alt="name ? `${name} 的头像` : '用户头像'"
    @error="failed = true"
  />
  <span v-else class="user-avatar avatar-fallback" :class="`size-${size}`" aria-hidden="true">
    {{ initial }}
  </span>
</template>

<style scoped>
.user-avatar {
  border-radius: 999px;
  display: inline-flex;
  flex-shrink: 0;
  object-fit: cover;
  overflow: hidden;
}

.size-sm {
  height: 28px;
  width: 28px;
}

.size-md {
  height: 56px;
  width: 56px;
}

.size-lg {
  height: 96px;
  width: 96px;
}

.avatar-fallback {
  align-items: center;
  background: linear-gradient(135deg, #eaf2ff 0%, #dbe8ff 100%);
  color: var(--color-accent);
  font-weight: 700;
  justify-content: center;
}

.size-sm.avatar-fallback {
  font-size: 12px;
}

.size-md.avatar-fallback {
  font-size: 22px;
}

.size-lg.avatar-fallback {
  font-size: 34px;
}
</style>
