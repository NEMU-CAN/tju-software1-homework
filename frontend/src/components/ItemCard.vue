<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import type { ItemSummary } from '@/types/api'

const props = defineProps<{ item: ItemSummary }>()

const timeText = computed(() =>
  new Intl.DateTimeFormat('zh-CN', { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' })
    .format(new Date(props.item.occurredStartAt)),
)
</script>

<template>
  <article class="item-card">
    <RouterLink class="item-card-link" :to="`/items/${item.id}`">
      <div class="item-card-topline">
        <span class="type-badge" :class="item.itemType.toLowerCase()">
          {{ item.itemType === 'LOST' ? '寻物' : '招领' }}
        </span>
        <span class="category-label">{{ item.category.name }}</span>
      </div>
      <h3>{{ item.title }}</h3>
      <p class="item-description">{{ item.publicDescription }}</p>
      <dl class="item-meta">
        <div><dt>地点</dt><dd>{{ item.locationText }}</dd></div>
        <div><dt>时间</dt><dd>{{ timeText }}</dd></div>
      </dl>
      <div class="item-card-footer">
        <span>{{ item.owner.displayName }}</span>
        <span class="read-more">查看详情 <b>→</b></span>
      </div>
    </RouterLink>
  </article>
</template>
