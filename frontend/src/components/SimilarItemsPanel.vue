<script setup lang="ts">
import { ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { similarityApi } from '@/api/similarity'
import type { SimilarityResult } from '@/types/api'

const props = defineProps<{ itemId: string }>()
const result = ref<SimilarityResult | null>(null)
const loading = ref(true)
const error = ref('')

let requestSeq = 0

watch(() => props.itemId, async (nextItemId) => {
  const current = ++requestSeq
  loading.value = true
  error.value = ''
  result.value = null
  try {
    const data = await similarityApi.find(nextItemId)
    if (current === requestSeq) {
      result.value = data
    }
  } catch (reason) {
    if (current === requestSeq) {
      error.value = reason instanceof Error ? reason.message : '相似推荐加载失败'
    }
  } finally {
    if (current === requestSeq) {
      loading.value = false
    }
  }
}, { immediate: true })

const labels = { CATEGORY: '类别', KEYWORD: '描述', LOCATION: '地点', TIME: '时间' }
</script>

<template>
  <section class="similar-panel">
    <div class="section-heading compact">
      <div><p class="eyebrow">CLUE MATCHING</p><h2>相似线索</h2></div>
      <span v-if="result" class="mode-label">{{ result.mode === 'LOCAL_BASELINE' ? '本地规则' : 'AI 排序' }}</span>
    </div>
    <p v-if="loading" class="muted-copy">正在比对公开线索…</p>
    <p v-else-if="error" class="error-banner">{{ error }}</p>
    <template v-else-if="result">
      <div v-if="result.degraded" class="degraded-banner">{{ result.degradedReason }}</div>
      <div v-if="result.candidates.length" class="similar-list">
        <RouterLink v-for="candidate in result.candidates" :key="candidate.item.id" :to="`/items/${candidate.item.id}`" class="similar-card">
          <div class="score-ring"><strong>{{ Math.round(candidate.score * 100) }}</strong><small>%</small></div>
          <div>
            <span class="type-badge" :class="candidate.item.itemType.toLowerCase()">{{ candidate.item.itemType === 'LOST' ? '寻物' : '招领' }}</span>
            <h3>{{ candidate.item.title }}</h3>
            <div class="factor-tags">
              <span v-for="factor in candidate.factors.filter(value => value.contribution > 0)" :key="factor.type" :title="factor.description">
                {{ labels[factor.type] }} +{{ Math.round(factor.contribution * 100) }}
              </span>
            </div>
          </div>
        </RouterLink>
      </div>
      <p v-else class="muted-copy">暂未发现达到推荐阈值的相反类型公开记录。</p>
      <p class="similar-disclaimer">{{ result.disclaimer }}</p>
    </template>
  </section>
</template>
