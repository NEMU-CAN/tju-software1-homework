<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { catalogApi } from '@/api/catalog'
import LoadingState from '@/components/LoadingState.vue'
import SimilarItemsPanel from '@/components/SimilarItemsPanel.vue'
import ReportModal from '@/components/ReportModal.vue'
import { useAuthStore } from '@/stores/auth'
import type { ItemDetail } from '@/types/api'

const props = defineProps<{ id: string }>()
const item = ref<ItemDetail | null>(null)
const error = ref('')
const reportOpen = ref(false)
const reportNotice = ref('')
const auth = useAuthStore()

const occurredTime = computed(() => item.value
  ? new Intl.DateTimeFormat('zh-CN', { dateStyle: 'long', timeStyle: 'short' }).format(new Date(item.value.occurredStartAt))
  : '')

onMounted(async () => {
  try {
    item.value = await catalogApi.item(props.id)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '记录加载失败'
  }
})
</script>

<template>
  <section class="section detail-section">
    <div class="container">
      <RouterLink class="back-link" to="/items">← 返回失物广场</RouterLink>
      <LoadingState v-if="!item && !error" />
      <div v-else-if="error" class="empty-state"><h2>暂时无法查看</h2><p>{{ error }}</p></div>
      <article v-else-if="item" class="detail-layout">
        <div class="detail-main">
          <div class="detail-heading">
            <div class="item-card-topline">
              <span class="type-badge" :class="item.itemType.toLowerCase()">{{ item.itemType === 'LOST' ? '寻物' : '招领' }}</span>
              <span class="category-label">{{ item.category.name }}</span>
            </div>
            <h1>{{ item.title }}</h1>
            <p>由 {{ item.owner.displayName }} 发布 · {{ item.status === 'MATCHING' ? '正在核验申请' : '等待有效线索' }}</p>
          </div>
          <div class="detail-block"><h2>公开描述</h2><p>{{ item.publicDescription }}</p></div>
          <div class="detail-facts">
            <div><span>发生时间</span><strong>{{ occurredTime }}</strong></div>
            <div><span>地点</span><strong>{{ item.locationText }}</strong></div>
            <div><span>联系策略</span><strong>仅通过平台中转</strong></div>
          </div>
          <div class="privacy-callout">
            <strong>隐私提醒</strong>
            <p>公开详情不会展示物品私密特征。提交认领时，请说明只有失主可能知道的信息，避免填写证件号、电话或住址。</p>
          </div>
          <SimilarItemsPanel :item-id="item.id" />
        </div>
        <aside class="detail-action-card">
          <span class="status-dot"></span>
          <h2>{{ item.claimable ? '这可能是你的物品？' : '正在寻找相关拾获线索' }}</h2>
          <p>{{ item.claimable ? '提交非公开的所有权证明，由发布者或管理员人工核验。' : '相似推荐模块将在后续迭代接入。' }}</p>
          <RouterLink v-if="item.claimable" class="button button-primary full-width" to="/me/claims">提交认领申请</RouterLink>
          <RouterLink v-else class="button button-ghost full-width" to="/items">继续查找</RouterLink>
          <small>推荐与申请都不能自动证明物品归属。</small>
          <button v-if="auth.isLoggedIn" class="report-link" type="button" @click="reportOpen = true">举报这条记录</button>
          <p v-if="reportNotice" class="success-note">{{ reportNotice }}</p>
        </aside>
      </article>
    </div>
    <ReportModal v-if="item && reportOpen" :item-id="item.id" @close="reportOpen = false" @submitted="reportNotice = '举报已提交，管理员会尽快核查。'" />
  </section>
</template>
