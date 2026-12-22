<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { moderationApi } from '@/api/moderation'
import type { AuditLog, OwnedItemDetail, ReportDetail } from '@/types/api'

type Tab = 'review' | 'reports' | 'audit'
const tab = ref<Tab>('review')
const queue = ref<OwnedItemDetail[]>([])
const reports = ref<ReportDetail[]>([])
const logs = ref<AuditLog[]>([])
const loading = ref(true)
const error = ref('')
const notice = ref('')
const reviewNotes = ref<Record<string, string>>({})
const visibilityReasons = ref<Record<string, string>>({})
const resolutionNotes = ref<Record<string, string>>({})
const resolutionActions = ref<Record<string, string>>({})
const busyId = ref('')

const pendingReports = computed(() => reports.value.filter(report => report.status === 'PENDING'))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [reviewData, reportData, auditData] = await Promise.all([
      moderationApi.reviewQueue(), moderationApi.reports(), moderationApi.auditLogs(),
    ])
    queue.value = reviewData.content
    reports.value = reportData.content
    logs.value = auditData.content
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '管理数据加载失败'
  } finally {
    loading.value = false
  }
}

async function review(item: OwnedItemDetail, action: 'APPROVE' | 'REJECT') {
  const note = reviewNotes.value[item.id]?.trim()
  if (action === 'REJECT' && !note) {
    error.value = '驳回时必须填写审核意见'
    return
  }
  await run(item.id, async () => {
    await moderationApi.reviewItem(item.id, action, item.version, note)
    notice.value = action === 'APPROVE' ? '记录已审核通过' : '记录已驳回并通知发布者'
    await load()
  })
}

async function changeVisibility(item: OwnedItemDetail) {
  const reason = visibilityReasons.value[item.id]?.trim()
  if (!reason || reason.length < 2) {
    error.value = '隐藏或恢复前请填写至少 2 个字的操作原因'
    return
  }
  const target = item.visibilityStatus === 'PUBLIC' ? 'HIDDEN' : 'PUBLIC'
  if (!window.confirm(`确认${target === 'HIDDEN' ? '隐藏' : '恢复公开'}“${item.title}”吗？`)) return
  await run(item.id, async () => {
    await moderationApi.changeVisibility(item.id, target, reason, item.version)
    notice.value = target === 'HIDDEN' ? '记录已隐藏' : '记录已恢复公开'
    await load()
  })
}

async function resolve(report: ReportDetail, status: 'RESOLVED' | 'IGNORED') {
  const note = resolutionNotes.value[report.id]?.trim()
  const action = status === 'IGNORED' ? 'NONE' : (resolutionActions.value[report.id] || 'NONE')
  if (!note) {
    error.value = '请填写举报处理说明'
    return
  }
  await run(report.id, async () => {
    await moderationApi.resolveReport(report.id, status, action, note)
    notice.value = '举报已处理，相关用户已收到通知'
    await load()
  })
}

async function run(id: string, operation: () => Promise<void>) {
  busyId.value = id
  error.value = ''
  notice.value = ''
  try { await operation() } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '操作失败'
  } finally { busyId.value = '' }
}

function formatTime(value: string) {
  return new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value))
}

onMounted(load)
</script>

<template>
  <section class="admin-hero">
    <div class="container admin-hero-inner">
      <div><p class="eyebrow">TRUST & SAFETY</p><h1>内容治理工作台</h1><p>审核公开内容、处理举报，并通过审计轨迹保障每次治理操作可追溯。</p></div>
      <div class="admin-stats"><div><strong>{{ queue.length }}</strong><span>待审核</span></div><div><strong>{{ pendingReports.length }}</strong><span>待处理举报</span></div><div><strong>{{ logs.length }}</strong><span>近期审计</span></div></div>
    </div>
  </section>
  <section class="section admin-section">
    <div class="container">
      <div class="admin-tabs" role="tablist">
        <button :class="{ active: tab === 'review' }" @click="tab = 'review'">审核队列 <span>{{ queue.length }}</span></button>
        <button :class="{ active: tab === 'reports' }" @click="tab = 'reports'">举报处理 <span>{{ pendingReports.length }}</span></button>
        <button :class="{ active: tab === 'audit' }" @click="tab = 'audit'">审计日志</button>
      </div>
      <p v-if="error" class="error-banner admin-feedback">{{ error }}</p>
      <p v-if="notice" class="success-banner admin-feedback">{{ notice }}</p>
      <div v-if="loading" class="loading-state"><span></span><span></span><span></span><p>正在加载治理数据</p></div>

      <div v-else-if="tab === 'review'" class="admin-list">
        <article v-for="item in queue" :key="item.id" class="review-card">
          <div class="review-card-main">
            <div class="item-card-topline"><span class="type-badge" :class="item.itemType.toLowerCase()">{{ item.itemType === 'LOST' ? '寻物' : '招领' }}</span><span class="category-label">{{ item.category.name }} · {{ item.owner.displayName }}</span></div>
            <h2>{{ item.title }}</h2><p>{{ item.publicDescription }}</p>
            <dl><div><dt>地点</dt><dd>{{ item.locationText }}</dd></div><div><dt>私密核验线索</dt><dd>{{ item.privateHints || '未填写' }}</dd></div></dl>
          </div>
          <div class="review-actions"><textarea v-model="reviewNotes[item.id]" rows="3" maxlength="300" placeholder="驳回时填写审核意见"></textarea><div><button class="button button-ghost" :disabled="busyId === item.id" @click="review(item, 'REJECT')">驳回修改</button><button class="button button-primary" :disabled="busyId === item.id" @click="review(item, 'APPROVE')">审核通过</button></div><div class="visibility-control"><input v-model="visibilityReasons[item.id]" maxlength="300" placeholder="隐藏/恢复操作原因"><button class="text-button" :disabled="busyId === item.id" @click="changeVisibility(item)">{{ item.visibilityStatus === 'PUBLIC' ? '隐藏记录' : '恢复公开' }}</button></div></div>
        </article>
        <div v-if="!queue.length" class="empty-state"><span>✓</span><h3>审核队列已清空</h3><p>当前没有等待审核的记录。</p></div>
      </div>

      <div v-else-if="tab === 'reports'" class="admin-list">
        <article v-for="report in reports" :key="report.id" class="report-row" :class="{ resolved: report.status !== 'PENDING' }">
          <div><span class="status-label">{{ report.status }}</span><small>{{ formatTime(report.createdAt) }} · {{ report.reporter.displayName }}</small><h2>{{ report.reasonCode }}</h2><p>{{ report.description }}</p><RouterLink class="text-link" :to="`/items/${report.itemId}`">查看目标记录 →</RouterLink></div>
          <div v-if="report.status === 'PENDING'" class="resolution-form"><select v-model="resolutionActions[report.id]"><option value="NONE">仅记录处理</option><option value="HIDE">隐藏记录</option><option value="RESTORE">恢复公开</option><option value="CLOSE">关闭记录</option><option value="REQUEST_EDIT">要求修改</option></select><textarea v-model="resolutionNotes[report.id]" rows="3" maxlength="500" placeholder="填写处理结论"></textarea><div><button class="text-button" @click="resolve(report, 'IGNORED')">忽略举报</button><button class="button button-primary button-small" @click="resolve(report, 'RESOLVED')">确认处理</button></div></div>
          <div v-else class="resolution-summary"><strong>{{ report.resolutionAction }}</strong><p>{{ report.resolutionNote }}</p></div>
        </article>
      </div>

      <div v-else class="audit-table-wrap"><table class="audit-table"><thead><tr><th>时间</th><th>操作人</th><th>动作</th><th>对象</th><th>摘要</th></tr></thead><tbody><tr v-for="log in logs" :key="log.id"><td>{{ formatTime(log.createdAt) }}</td><td>{{ log.actor.displayName }}</td><td><code>{{ log.action }}</code></td><td>{{ log.targetType }}<small>{{ log.targetId.slice(0, 8) }}</small></td><td>{{ log.summary }}</td></tr></tbody></table></div>
    </div>
  </section>
</template>
