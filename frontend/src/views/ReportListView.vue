<script setup lang="ts">
const notice = "报告生成与历史列表接口尚未实现，先完成登录与退出功能。";
</script>

<template>
  <section class="stack">
    <header>
      <h1>报告分析</h1>
      <p class="muted">每场面试结束后生成逐题复盘，并分别呈现技术能力与沟通、职业素养。</p>
    </header>

    <p class="card notice">{{ notice }}</p>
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
</style>
