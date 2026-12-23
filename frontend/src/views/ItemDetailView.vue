<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { catalogApi } from '@/api/catalog'
import ClaimApplyModal from '@/components/ClaimApplyModal.vue'
import LoadingState from '@/components/LoadingState.vue'
import ReportModal from '@/components/ReportModal.vue'
import SimilarItemsPanel from '@/components/SimilarItemsPanel.vue'
import { useAuthStore } from '@/stores/auth'
import type { ClaimDetail, ItemDetail } from '@/types/api'

const props = defineProps<{ id: string }>()
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const item = ref<ItemDetail | null>(null)
const error = ref('')
const showClaimModal = ref(false)
const claimNotice = ref('')
const claimSubmitted = ref(false)
const reportOpen = ref(false)
const reportNotice = ref('')

const occurredTime = computed(() => item.value
  ? new Intl.DateTimeFormat('zh-CN', { dateStyle: 'long', timeStyle: 'short' }).format(new Date(item.value.occurredStartAt))
  : '')

const canClaim = computed(() => {
  const current = item.value
  if (!current) return false
  return current.itemType === 'FOUND'
    && current.visibilityStatus === 'PUBLIC'
    && (current.status === 'OPEN' || current.status === 'MATCHING')
    && current.owner.id !== auth.user?.id
    && !claimSubmitted.value
})

const asideTitle = computed(() => {
  const current = item.value
  if (!current) return ''
  if (claimSubmitted.value) return '认领申请已提交'
  if (canClaim.value) return '这可能是你的物品？'
  if (current.itemType === 'LOST') return '正在寻找相关拾获线索'
  if (current.owner.id === auth.user?.id) return '这是你发布的记录'
  return '当前记录暂不接受认领'
})

const asideText = computed(() => {
  const current = item.value
  if (!current) return ''
  if (claimSubmitted.value) return '请等待发布者核验，可在“我的认领”查看进度或补充材料。'
  if (canClaim.value) return '提交非公开的所有权证明，由发布者或管理员人工核验。'
  if (current.itemType === 'LOST') return '相似推荐结果仅供参考，不能自动证明物品归属。'
  if (current.owner.id === auth.user?.id) return '你不能认领自己发布的物品，请等待其他同学提交线索。'
  return '只有公开且处于可认领状态的拾获记录可以提交认领申请。'
})

let loadGeneration = 0

async function loadItem(targetId: string) {
  const current = ++loadGeneration
  item.value = null
  error.value = ''
  showClaimModal.value = false
  claimNotice.value = ''
  claimSubmitted.value = false
  reportOpen.value = false
  reportNotice.value = ''
  try {
    const detail = await catalogApi.item(targetId)
    if (current === loadGeneration) {
      item.value = detail
    }
  } catch (reason) {
    if (current === loadGeneration) {
      error.value = reason instanceof Error ? reason.message : '记录加载失败'
    }
  }
}

watch(() => props.id, (nextId) => {
  void loadItem(nextId)
}, { immediate: true })

function openClaim() {
  if (!auth.isLoggedIn) {
    void router.push({ name: 'login', query: { redirect: route.fullPath } })
    return
  }
  showClaimModal.value = true
}

async function handleClaimed(claim: ClaimDetail) {
  showClaimModal.value = false
  claimSubmitted.value = true
  claimNotice.value = `认领申请已提交（状态：待处理），等待发布者核验。申请编号：${claim.id.slice(0, 8)}`
  try {
    item.value = await catalogApi.item(props.id)
  } catch {
    // 认领申请已创建，详情刷新失败不覆盖当前展示
  }
}
</script>

<template>
  <section class="section detail-section">
    <div class="container">
      <RouterLink class="back-link" to="/items">← 返回失物广场</RouterLink>
      <div v-if="claimNotice" class="detail-notice" role="status">{{ claimNotice }}</div>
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
          <SimilarItemsPanel :key="item.id" :item-id="item.id" />
        </div>
        <aside class="detail-action-card">
          <span class="status-dot"></span>
          <h2>{{ asideTitle }}</h2>
          <p>{{ asideText }}</p>
          <button v-if="canClaim" class="button button-primary full-width" type="button" @click="openClaim">提交认领申请</button>
          <RouterLink v-else class="button button-ghost full-width" to="/items">继续查找</RouterLink>
          <small>推荐与申请都不能自动证明物品归属。</small>
          <button v-if="auth.isLoggedIn" class="report-link" type="button" @click="reportOpen = true">举报这条记录</button>
          <p v-if="reportNotice" class="success-note">{{ reportNotice }}</p>
        </aside>
      </article>
    </div>

    <ClaimApplyModal
      v-if="showClaimModal && item"
      :item="item"
      @close="showClaimModal = false"
      @success="handleClaimed"
    />
    <ReportModal
      v-if="item && reportOpen"
      :item-id="item.id"
      @close="reportOpen = false"
      @submitted="reportNotice = '举报已提交，管理员会尽快核查。'"
    />
  </section>
</template>

<style scoped>
.detail-notice {
  margin-bottom: 20px;
  padding: 12px 14px;
  border: 1px solid #bfd2bd;
  border-radius: 3px;
  background: var(--sage);
  color: var(--green-dark);
  font-size: 13px;
}
</style>
