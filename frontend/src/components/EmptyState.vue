<script setup lang="ts">
withDefaults(defineProps<{ title?: string; description?: string }>(), {
  title: '暂时没有找到相关记录',
  description: '可以换一个关键词或减少筛选条件再试试。',
})
</script>

<template>
  <div class="empty-state">
    <span aria-hidden="true">⌕</span>
    <h3>{{ title }}</h3>
    <p>{{ description }}</p>
  </div>
</template>
