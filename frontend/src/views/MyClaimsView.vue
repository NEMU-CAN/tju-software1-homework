<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { claimsApi } from '@/api/claims'
import { ApiError } from '@/api/client'
import EmptyState from '@/components/EmptyState.vue'
import LoadingState from '@/components/LoadingState.vue'
import type { ClaimAction, ClaimDetail, ClaimStatus, ItemStatus, PageMeta } from '@/types/api'

type Scope = 'submitted' | 'received'
type ActionType = ClaimAction | 'SUPPLEMENT' | 'WITHDRAW'

interface ActionConfig {
  label: string
  buttonClass: string
  fieldLabel: string
  placeholder: string
  required: boolean
  minLength: number
  maxLength: number
  confirmText: string
  doneText: string
}

const scope = ref<Scope>('submitted')
const statusFilter = ref('')
const claims = ref<ClaimDetail[]>([])
const page = ref<PageMeta | null>(null)
const loading = ref(false)
const error = ref('')
const notice = ref('')

const active = ref<{ claimId: string; action: ActionType } | null>(null)
const actionNote = ref('')
const actionError = ref('')
const submitting = ref(false)

const STATUS_LABEL: Record<ClaimStatus, string> = {
  PENDING: '待处理',
  NEED_MORE_INFO: '待补充',
  APPROVED: '已通过',
  REJECTED: '已拒绝',
  WITHDRAWN: '已撤回',
}

const STATUS_OPTIONS: Array<{ value: ClaimStatus; label: string }> = [
  { value: 'PENDING', label: '待处理' },
  { value: 'NEED_MORE_INFO', label: '待补充' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已拒绝' },
  { value: 'WITHDRAWN', label: '已撤回' },
]

const ITEM_STATUS_LABEL: Record<ItemStatus, string> = {
  PENDING_REVIEW: '待审核',
  REJECTED: '已驳回',
  OPEN: '可认领',
  MATCHING: '核验中',
  RETURNED: '已归还',
  CLOSED: '已关闭',
}

const ACTION_CONFIG: Record<ActionType, ActionConfig> = {
  REQUEST_MORE_INFO: {
    label: '请求补充',
    buttonClass: 'button-ghost',
    fieldLabel: '补充要求（必填）',
    placeholder: '说明需要申请人补充哪些证明材料……',
    required: true,
    minLength: 1,
    maxLength: 500,
    confirmText: '发送补充要求',
    doneText: '已请求申请人补充材料',
  },
  APPROVE: {
    label: '批准',
    buttonClass: 'button-primary',
    fieldLabel: '通过说明（选填）',
    placeholder: '可填写核验结论或归还安排……',
    required: false,
    minLength: 0,
    maxLength: 500,
    confirmText: '确认批准',
    doneText: '已批准该认领申请，记录已标记为已归还',
  },
  REJECT: {
    label: '拒绝',
    buttonClass: 'claim-button-danger',
    fieldLabel: '拒绝原因（必填）',
    placeholder: '说明申请未通过的原因……',
    required: true,
    minLength: 1,
    maxLength: 500,
    confirmText: '确认拒绝',
    doneText: '已拒绝该认领申请',
  },
  SUPPLEMENT: {
    label: '补充材料',
    buttonClass: 'button-primary',
    fieldLabel: '补充材料（10–800 字）',
    placeholder: '补充只有失主可能知道的物品特征、时间或地点细节……',
    required: true,
    minLength: 10,
    maxLength: 800,
    confirmText: '提交补充材料',
    doneText: '补充材料已提交，申请重新进入待处理',
  },
  WITHDRAW: {
    label: '撤回申请',
    buttonClass: 'claim-button-danger',
    fieldLabel: '撤回说明（选填，300 字以内）',
    placeholder: '可说明撤回原因……',
    required: false,
    minLength: 0,
    maxLength: 300,
    confirmText: '确认撤回',
    doneText: '认领申请已撤回',
  },
}

const activeConfig = computed(() => (active.value ? ACTION_CONFIG[active.value.action] : null))
const activeClaim = computed(() => (
  active.value ? claims.value.find((claim) => claim.id === active.value?.claimId) ?? null : null
))

const timeFormatter = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })

function formatTime(value?: string | null) {
  return value ? timeFormatter.format(new Date(value)) : ''
}

function actionsFor(claim: ClaimDetail): ActionType[] {
  if (scope.value === 'submitted') {
    const actions: ActionType[] = []
    if (claim.status === 'NEED_MORE_INFO') actions.push('SUPPLEMENT')
    if (claim.status === 'PENDING' || claim.status === 'NEED_MORE_INFO') actions.push('WITHDRAW')
    return actions
  }
  if (claim.status === 'PENDING') return ['REQUEST_MORE_INFO', 'APPROVE', 'REJECT']
  if (claim.status === 'NEED_MORE_INFO') return ['REJECT']
  return []
}

async function load(targetPage = 1) {
  loading.value = true
  error.value = ''
  try {
    const result = await claimsApi.listMine({
      scope: scope.value,
      status: statusFilter.value ? statusFilter.value as ClaimStatus : undefined,
      page: targetPage,
      size: 10,
    })
    claims.value = result.content
    page.value = result.page
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '认领申请加载失败'
  } finally {
    loading.value = false
  }
}

function openAction(claim: ClaimDetail, action: ActionType) {
  active.value = { claimId: claim.id, action }
  actionNote.value = ''
  actionError.value = ''
  notice.value = ''
}

function cancelAction() {
  active.value = null
  actionNote.value = ''
  actionError.value = ''
}

async function submitAction() {
  const currentAction = active.value
  const claim = activeClaim.value
  const config = activeConfig.value
  if (!currentAction || !claim || !config || submitting.value) return

  const note = actionNote.value.trim()
  actionError.value = ''
  if (config.required && note.length === 0) {
    actionError.value = `请填写${config.fieldLabel}`
    return
  }
  if (note.length > 0 && note.length < config.minLength) {
    actionError.value = `说明至少需要 ${config.minLength} 个字符`
    return
  }
  if (note.length > config.maxLength) {
    actionError.value = `说明不能超过 ${config.maxLength} 个字符`
    return
  }

  submitting.value = true
  try {
    if (currentAction.action === 'SUPPLEMENT') {
      await claimsApi.supplement(claim.id, { supplementNote: note, version: claim.version })
    } else if (currentAction.action === 'WITHDRAW') {
      await claimsApi.withdraw(claim.id, { note: note || undefined, version: claim.version })
    } else {
      await claimsApi.decide(claim.id, {
        action: currentAction.action,
        decisionNote: note || undefined,
        version: claim.version,
      })
    }
    notice.value = config.doneText
    active.value = null
    actionNote.value = ''
    await load(page.value?.number ?? 1)
  } catch (reason) {
    actionError.value = reason instanceof Error ? reason.message : '操作失败，请稍后再试'
    if (reason instanceof ApiError && (reason.code === 'VERSION_CONFLICT' || reason.code === 'INVALID_STATE_TRANSITION')) {
      await load(page.value?.number ?? 1)
    }
  } finally {
    submitting.value = false
  }
}

watch([scope, statusFilter], () => {
  active.value = null
  actionNote.value = ''
  actionError.value = ''
  notice.value = ''
  void load(1)
})

onMounted(() => {
  void load(1)
})
</script>

<template>
  <section class="page-intro">
    <div class="container page-intro-inner">
      <div>
        <p class="eyebrow">Claim desk</p>
        <h1>我的认领</h1>
      </div>
      <p>集中处理你发起的认领申请，以及你发布的记录收到的申请。核验说明只对相关方可见。</p>
    </div>
  </section>

  <section class="section claim-section">
    <div class="container">
      <div class="claim-toolbar">
        <div class="claim-tabs" role="tablist" aria-label="认领视图">
          <button
            type="button"
            role="tab"
            :aria-selected="scope === 'submitted'"
            :class="{ active: scope === 'submitted' }"
            @click="scope = 'submitted'"
          >我发起的认领</button>
          <button
            type="button"
            role="tab"
            :aria-selected="scope === 'received'"
            :class="{ active: scope === 'received' }"
            @click="scope = 'received'"
          >我收到的认领</button>
        </div>

        <label class="claim-filter">
          申请状态
          <select v-model="statusFilter">
            <option value="">全部状态</option>
            <option v-for="option in STATUS_OPTIONS" :key="option.value" :value="option.value">
              {{ option.label }}
            </option>
          </select>
        </label>
      </div>

      <div class="claim-summary">
        <p v-if="page">共 <strong>{{ page.totalElements }}</strong> 条{{ scope === 'submitted' ? '我发起的' : '我收到的' }}认领申请</p>
        <span>{{ scope === 'submitted' ? '最新的申请排在前面' : '这里只显示你发布记录收到的申请' }}</span>
      </div>

      <div v-if="notice" class="success-banner" role="status">{{ notice }}</div>

      <LoadingState v-if="loading" />
      <div v-else-if="error" class="error-banner">
        {{ error }}
        <button class="text-button" type="button" @click="load(page?.number ?? 1)">重试</button>
      </div>
      <EmptyState
        v-else-if="!claims.length"
        :title="scope === 'submitted' ? '你还没有提交过认领申请' : '还没有收到认领申请'"
        :description="scope === 'submitted'
          ? '在失物广场找到可能是你的拾获记录后，可以在详情页提交认领申请。'
          : '当其他同学对你发布的记录提交认领申请后，会显示在这里。'"
      />
      <div v-else class="claim-list">
        <article v-for="claim in claims" :key="claim.id" class="claim-card">
          <header class="claim-card-head">
            <div class="claim-card-topline">
              <span class="claim-status-badge" :class="`status-${claim.status.toLowerCase()}`">
                {{ STATUS_LABEL[claim.status] }}
              </span>
              <span class="category-label">{{ claim.item.category.name }} · {{ claim.item.itemType === 'LOST' ? '寻物' : '招领' }}</span>
            </div>
            <time>{{ formatTime(claim.createdAt) }}</time>
          </header>

          <h3 class="claim-card-title">
            <RouterLink
              v-if="claim.item.status === 'OPEN' || claim.item.status === 'MATCHING'"
              :to="`/items/${claim.item.id}`"
            >{{ claim.item.title }}</RouterLink>
            <span v-else>{{ claim.item.title }}</span>
          </h3>
          <p class="claim-card-sub">
            <template v-if="scope === 'submitted'">发布者：{{ claim.item.owner.displayName }}</template>
            <template v-else>申请人：{{ claim.applicant.displayName }}</template>
            · 记录状态：{{ ITEM_STATUS_LABEL[claim.item.status] }}
          </p>

          <dl class="claim-details">
            <div>
              <dt>核验说明</dt>
              <dd>{{ claim.proofNote }}</dd>
            </div>
            <div v-if="claim.supplementNote">
              <dt>补充材料</dt>
              <dd>{{ claim.supplementNote }}</dd>
            </div>
            <div v-if="claim.decisionNote">
              <dt>{{ claim.status === 'WITHDRAWN' ? '撤回说明' : '处理说明' }}</dt>
              <dd>{{ claim.decisionNote }}</dd>
            </div>
            <div v-if="claim.handler">
              <dt>处理人</dt>
              <dd>
                {{ claim.handler.displayName }}
                <template v-if="claim.handledAt"> · {{ formatTime(claim.handledAt) }}</template>
              </dd>
            </div>
          </dl>

          <div v-if="actionsFor(claim).length" class="claim-actions">
            <button
              v-for="action in actionsFor(claim)"
              :key="action"
              class="button button-small"
              :class="ACTION_CONFIG[action].buttonClass"
              type="button"
              @click="openAction(claim, action)"
            >{{ ACTION_CONFIG[action].label }}</button>
          </div>

          <div v-if="active && active.claimId === claim.id && activeConfig" class="claim-action-panel">
            <label class="claim-action-label">
              {{ activeConfig.fieldLabel }}
              <textarea
                v-model="actionNote"
                rows="3"
                :maxlength="activeConfig.maxLength"
                :disabled="submitting"
                :placeholder="activeConfig.placeholder"
              ></textarea>
            </label>
            <div class="claim-action-meta">
              <span>{{ activeConfig.required ? '必填' : '选填' }} · {{ actionNote.trim().length }} / {{ activeConfig.maxLength }}</span>
              <span v-if="activeConfig.minLength > 0">至少 {{ activeConfig.minLength }} 字</span>
            </div>
            <div v-if="actionError" class="error-banner">{{ actionError }}</div>
            <div class="claim-action-buttons">
              <button class="button button-ghost button-small" type="button" :disabled="submitting" @click="cancelAction">取消</button>
              <button class="button button-primary button-small" type="button" :disabled="submitting" @click="submitAction">
                {{ submitting ? '正在提交…' : activeConfig.confirmText }}
              </button>
            </div>
          </div>
        </article>
      </div>

      <div v-if="page && page.totalPages > 1" class="claim-pagination">
        <button
          class="button button-small button-ghost"
          type="button"
          :disabled="page.number <= 1 || loading"
          @click="load(page.number - 1)"
        >上一页</button>
        <span>第 {{ page.number }} / {{ page.totalPages }} 页</span>
        <button
          class="button button-small button-ghost"
          type="button"
          :disabled="page.number >= page.totalPages || loading"
          @click="load(page.number + 1)"
        >下一页</button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.claim-section { background: var(--paper); }
.claim-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding-bottom: 22px;
  border-bottom: 1px solid var(--line);
}
.claim-tabs { display: inline-flex; border: 1px solid var(--ink); border-radius: 4px; overflow: hidden; }
.claim-tabs button {
  min-height: 42px;
  padding: 0 22px;
  border: 0;
  border-right: 1px solid var(--ink);
  background: transparent;
  cursor: pointer;
  font-size: 13px;
  font-weight: 600;
}
.claim-tabs button:last-child { border-right: 0; }
.claim-tabs button.active { background: var(--green); color: var(--paper); }
.claim-filter { display: flex; align-items: center; gap: 10px; color: var(--muted); font-size: 13px; }
.claim-filter select {
  height: 38px;
  padding: 0 10px;
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--white);
  color: var(--ink);
}
.claim-summary {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  min-height: 50px;
  padding-top: 16px;
  color: var(--muted);
  font-size: 13px;
}
.claim-summary strong { color: var(--ink); }
.success-banner {
  margin: 8px 0 18px;
  padding: 12px 14px;
  border: 1px solid #bfd2bd;
  border-radius: 3px;
  background: var(--sage);
  color: var(--green-dark);
  font-size: 13px;
}
.claim-list { display: grid; gap: 18px; }
.claim-card {
  padding: 22px 24px;
  border: 1px solid var(--line);
  border-radius: 4px;
  background: var(--white);
}
.claim-card-head { display: flex; justify-content: space-between; gap: 16px; align-items: center; }
.claim-card-topline { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.claim-card-head time { flex: none; color: var(--muted); font-size: 12px; }
.claim-status-badge {
  padding: 4px 9px;
  border-radius: 2px;
  font-size: 11px;
  font-weight: 700;
}
.status-pending { color: #76531f; background: #f6ead4; }
.status-need_more_info { color: #8b4526; background: #f4dfd0; }
.status-approved { color: #28503e; background: var(--sage); }
.status-rejected { color: #852d28; background: #f7e1dd; }
.status-withdrawn { color: #5d6259; background: #e8e6df; }
.claim-card-title { margin: 14px 0 8px; font: 600 21px/1.5 'Noto Serif SC', serif; }
.claim-card-title a:hover { color: var(--green); }
.claim-card-sub { color: var(--muted); font-size: 13px; }
.claim-details { display: grid; gap: 12px; margin: 18px 0 0; padding: 16px 0; border-top: 1px solid var(--line); border-bottom: 1px solid var(--line); }
.claim-details div { display: grid; grid-template-columns: 84px 1fr; gap: 12px; font-size: 13px; }
.claim-details dt { color: var(--muted); }
.claim-details dd { margin: 0; line-height: 1.8; overflow-wrap: anywhere; }
.claim-actions { display: flex; flex-wrap: wrap; gap: 9px; margin-top: 16px; }
.claim-links { display: flex; gap: 12px; margin-top: 14px; font-size: 13px; }
.claim-button-danger { color: #7d3226; background: #f4dfd0; border-color: #e1b49c; }
.claim-button-danger:hover { background: #efd1bf; }
.claim-action-panel {
  margin-top: 16px;
  padding: 16px;
  border: 1px dashed #aeb3aa;
  border-radius: 4px;
  background: var(--canvas);
}
.claim-action-label { display: grid; gap: 8px; font-size: 13px; font-weight: 600; }
.claim-action-label textarea {
  width: 100%;
  padding: 11px;
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--white);
  color: var(--ink);
  font: inherit;
  line-height: 1.7;
  resize: vertical;
}
.claim-action-label textarea:focus { outline: none; border-color: var(--green); }
.claim-action-meta {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin: 7px 0 12px;
  color: var(--muted);
  font-size: 12px;
}
.claim-action-buttons { display: flex; justify-content: flex-end; gap: 9px; }
.claim-pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  margin-top: 30px;
  color: var(--muted);
  font-size: 13px;
}
@media (max-width: 680px) {
  .claim-toolbar { align-items: stretch; flex-direction: column; }
  .claim-tabs { width: 100%; }
  .claim-tabs button { flex: 1; padding: 0 12px; }
  .claim-filter { justify-content: space-between; }
  .claim-summary { flex-direction: column; gap: 4px; }
  .claim-card { padding: 18px; }
  .claim-details div { grid-template-columns: 1fr; gap: 4px; }
}
</style>
