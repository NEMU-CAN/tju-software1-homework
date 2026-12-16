<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { catalogApi } from '@/api/catalog'
import ItemCard from '@/components/ItemCard.vue'
import LoadingState from '@/components/LoadingState.vue'
import EmptyState from '@/components/EmptyState.vue'
import type { Category, ItemSummary, PageMeta } from '@/types/api'

const route = useRoute()
const router = useRouter()
const categories = ref<Category[]>([])
const items = ref<ItemSummary[]>([])
const page = ref<PageMeta | null>(null)
const loading = ref(false)
const error = ref('')
const filters = reactive({
  keyword: String(route.query.keyword ?? ''),
  itemType: String(route.query.itemType ?? '') as '' | 'LOST' | 'FOUND',
  categoryId: String(route.query.categoryId ?? ''),
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await catalogApi.items({ ...filters, page: 1, size: 20 })
    items.value = result.content
    page.value = result.page
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '加载失败，请稍后再试'
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  router.replace({ query: { ...filters } })
  load()
}

function reset() {
  filters.keyword = ''
  filters.itemType = ''
  filters.categoryId = ''
  applyFilters()
}

watch(() => route.query.keyword, value => {
  const next = String(value ?? '')
  if (next !== filters.keyword) {
    filters.keyword = next
    load()
  }
})

onMounted(async () => {
  categories.value = await catalogApi.categories()
  await load()
})
</script>

<template>
  <section class="page-intro">
    <div class="container page-intro-inner">
      <div><p class="eyebrow">Campus board</p><h1>失物广场</h1></div>
      <p>只展示已审核且当前有效的公开线索。认领前，请仔细核对时间、地点与物品特征。</p>
    </div>
  </section>

  <section class="section listing-section">
    <div class="container listing-layout">
      <aside class="filter-panel">
        <div class="filter-title"><h2>筛选线索</h2><button type="button" @click="reset">清空</button></div>
        <form @submit.prevent="applyFilters">
          <label>关键词<input v-model="filters.keyword" placeholder="物品、地点或特征" /></label>
          <fieldset>
            <legend>信息类型</legend>
            <div class="segmented">
              <button type="button" :class="{ active: filters.itemType === '' }" @click="filters.itemType = ''">全部</button>
              <button type="button" :class="{ active: filters.itemType === 'LOST' }" @click="filters.itemType = 'LOST'">寻物</button>
              <button type="button" :class="{ active: filters.itemType === 'FOUND' }" @click="filters.itemType = 'FOUND'">招领</button>
            </div>
          </fieldset>
          <label>物品类别
            <select v-model="filters.categoryId">
              <option value="">全部类别</option>
              <option v-for="category in categories" :key="category.id" :value="category.id">{{ category.name }}</option>
            </select>
          </label>
          <button class="button button-primary filter-submit" type="submit">应用筛选</button>
        </form>
      </aside>

      <div class="listing-results">
        <div class="result-summary">
          <p v-if="page">找到 <strong>{{ page.totalElements }}</strong> 条有效线索</p>
          <span>默认按发布时间排序</span>
        </div>
        <LoadingState v-if="loading" />
        <div v-else-if="error" class="error-banner">{{ error }}</div>
        <EmptyState v-else-if="!items.length" />
        <div v-else class="card-grid two-columns">
          <ItemCard v-for="item in items" :key="item.id" :item="item" />
        </div>
      </div>
    </div>
  </section>
</template>
