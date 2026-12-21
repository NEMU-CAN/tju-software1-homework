<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { catalogApi } from '@/api/catalog'
import ItemCard from '@/components/ItemCard.vue'
import LoadingState from '@/components/LoadingState.vue'
import type { ItemSummary } from '@/types/api'

const router = useRouter()
const keyword = ref('')
const recentItems = ref<ItemSummary[]>([])
const loading = ref(true)

onMounted(async () => {
  try {
    recentItems.value = (await catalogApi.items({ size: 3 })).content
  } finally {
    loading.value = false
  }
})

function search() {
  router.push({ path: '/items', query: keyword.value.trim() ? { keyword: keyword.value.trim() } : {} })
}
</script>

<template>
  <section class="hero">
    <div class="container hero-grid">
      <div class="hero-copy">
        <p class="eyebrow">校园失物招领平台</p>
        <h1>丢失的东西，<br><em>也许正在等你。</em></h1>
        <p class="hero-lead">汇集校内遗失与拾获线索，用清晰的流程和人工核验，让每件物品更安全地回到主人身边。</p>
        <form class="hero-search" @submit.prevent="search">
          <label class="sr-only" for="home-search">搜索物品</label>
          <input id="home-search" v-model="keyword" placeholder="搜索物品、地点或特征" />
          <button type="submit">查找线索</button>
        </form>
        <div class="hero-actions">
          <RouterLink class="button button-primary" to="/publish">我丢了东西</RouterLink>
          <RouterLink class="button button-ghost" to="/publish?type=FOUND">我捡到东西</RouterLink>
        </div>
      </div>
      <aside class="hero-note">
        <span class="note-number">01</span>
        <p>公开信息帮助寻找，私密特征只用于认领核验。</p>
        <div class="note-line"></div>
        <span class="note-number">02</span>
        <p>相似推荐只提供线索，最终归属始终由人工确认。</p>
      </aside>
    </div>
  </section>

  <section class="section section-muted">
    <div class="container">
      <div class="section-heading">
        <div><p class="eyebrow">Latest clues</p><h2>最新线索</h2></div>
        <RouterLink class="text-link" to="/items">查看全部 →</RouterLink>
      </div>
      <LoadingState v-if="loading" />
      <div v-else class="card-grid">
        <ItemCard v-for="item in recentItems" :key="item.id" :item="item" />
      </div>
    </div>
  </section>

  <section class="section process-section">
    <div class="container">
      <div class="section-heading compact"><div><p class="eyebrow">How it works</p><h2>三步完成认领</h2></div></div>
      <ol class="process-list">
        <li><span>01</span><div><h3>发布或查找</h3><p>按类别、时间、地点和关键词整理线索。</p></div></li>
        <li><span>02</span><div><h3>提交核验</h3><p>用不公开的物品特征证明所有权。</p></div></li>
        <li><span>03</span><div><h3>人工确认</h3><p>发布者核验申请，线下安全完成交接。</p></div></li>
      </ol>
    </div>
  </section>
</template>
