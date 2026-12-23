<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ApiError } from '@/api/client'
import { itemsApi, itemError, isFinal, type OwnedItemDetail } from '@/api/items'
import LoadingState from '@/components/LoadingState.vue'
import type { ItemStatus, PageResult } from '@/types/api'

const labels: Record<ItemStatus, string> = {
  PENDING_REVIEW: '待审核', REJECTED: '已驳回', OPEN: '开放中', MATCHING: '认领中', RETURNED: '已归还', CLOSED: '已关闭',
}
const status = ref<ItemStatus | ''>('')
const result = ref<PageResult<OwnedItemDetail> | null>(null)
const loading = ref(true)
const error = ref('')
const code = ref(0)
const closing = ref<OwnedItemDetail | null>(null)
const dialog = ref<HTMLDialogElement>()
const reason = ref('')
const busy = ref(false)
const notice = ref('')
let page = 1

function fail(cause: unknown) {
  code.value = cause instanceof ApiError ? cause.status : 0
  error.value = itemError(cause)
}

async function load(target = 1) {
  loading.value = true
  error.value = ''
  code.value = 0
  page = target
  try {
    const data = await itemsApi.mine(page, status.value)
    if (!data.content.length && page > 1) {
      page = Math.max(1, Math.min(page - 1, data.page.totalPages))
      result.value = await itemsApi.mine(page, status.value)
    } else result.value = data
  } catch (cause) {
    result.value = null
    fail(cause)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  const action = history.state?.itemAction
  if (action) {
    notice.value = action === 'create' ? '已提交审核，通过后将在广场展示。' : action === 'resubmit' ? '修改已保存，已重新提交审核。' : '修改已保存。'
    history.replaceState({ ...history.state, itemAction: null }, '')
  }
  load()
})

function openClose(item: OwnedItemDetail) {
  closing.value = item
  reason.value = error.value = notice.value = ''
  code.value = 0
  dialog.value?.showModal()
}
function cancel() {
  if (busy.value) return
  dialog.value?.close()
  closing.value = null
  reason.value = error.value = ''
}
async function confirmClose() {
  const item = closing.value
  if (!item || busy.value) return
  if (reason.value.trim().length < 2) {
    error.value = '请填写至少 2 个字符的关闭原因。'
    return
  }
  busy.value = true
  error.value = ''
  try {
    await itemsApi.close(item.id, reason.value.trim(), item.version)
    busy.value = false
    cancel()
    notice.value = '记录已关闭。你仍可在我的记录中查看关闭原因。'
    await load(page)
  } catch (cause) {
    fail(cause)
  } finally {
    busy.value = false
  }
}
function visible(item: OwnedItemDetail) {
  return item.visibilityStatus === 'PUBLIC' && (item.status === 'OPEN' || item.status === 'MATCHING')
}
function date(value: string) {
  return new Date(value).toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
}
</script>

<template>
  <section class="page-intro">
    <div class="container page-intro-inner">
      <div><p class="eyebrow">My listings</p><h1>我的记录</h1></div>
      <RouterLink class="button button-primary" to="/publish">＋ 发布信息</RouterLink>
    </div>
  </section>
  <section class="container records">
    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <div class="toolbar">
      <label>记录状态
        <select v-model="status" :disabled="loading" @change="load()">
          <option value="">全部状态</option>
          <option v-for="(name, key) in labels" :key="key" :value="key">{{ name }}</option>
        </select>
      </label>
      <span v-if="result && !loading" role="status">共 {{ result.page.totalElements }} 条</span>
      <button class="button button-small" :disabled="loading" @click="load(page)">刷新</button>
    </div>
    <LoadingState v-if="loading" />
    <div v-else-if="!result" class="empty-state">
      <p role="alert" class="error-banner">{{ error }}</p>
      <RouterLink v-if="code === 401" class="button" to="/login?redirect=/me/items">重新登录</RouterLink>
      <button v-else class="button" @click="load(page)">重试</button>
    </div>
    <div v-else-if="!result.content.length" class="empty-state">
      <h2>{{ status ? '没有符合条件的记录' : '还没有发布记录' }}</h2>
      <button v-if="status" class="button" @click="status = ''; load()">查看全部</button>
      <RouterLink v-else class="button button-primary" to="/publish">发布第一条记录</RouterLink>
    </div>
    <template v-else>
      <article v-for="item in result.content" :key="item.id">
        <div class="badges">
          <span class="type-badge" :class="{ found: item.itemType === 'FOUND' }">{{ item.itemType === 'FOUND' ? '拾获' : '遗失' }}</span>
          <span>{{ item.category.name }}</span>
          <strong :class="{ warning: item.status === 'REJECTED' }">{{ labels[item.status] }}</strong>
          <span :class="{ warning: item.visibilityStatus === 'HIDDEN' }">{{ item.visibilityStatus === 'HIDDEN' ? '已隐藏' : visible(item) ? '广场公开' : '未在广场展示' }}</span>
        </div>
        <h2>{{ item.title }}</h2>
        <p class="meta">{{ item.locationText }} · {{ date(item.occurredStartAt) }}<template v-if="item.occurredEndAt !== item.occurredStartAt"> 至 {{ date(item.occurredEndAt) }}</template></p>
        <p class="description">{{ item.publicDescription }}</p>
        <details v-if="item.privateHints?.trim()" class="hints">
          <summary>查看私密核验线索（仅本人和管理员可见）</summary>
          <p>{{ item.privateHints }}</p>
        </details>
        <p v-if="item.status === 'REJECTED'" class="error-banner">驳回原因：{{ item.reviewNote || '未提供' }}。修改后可重新提交审核。</p>
        <p v-if="item.closedReason" class="notice">关闭原因：{{ item.closedReason }}</p>
        <div class="actions">
          <small>更新于 {{ date(item.updatedAt) }}</small>
          <RouterLink v-if="visible(item)" class="text-link" :to="{ name: 'item-detail', params: { id: item.id } }">查看公开页</RouterLink>
          <template v-if="!isFinal(item.status)">
            <RouterLink class="button button-small button-primary" :to="{ name: 'publish', query: { edit: item.id } }">{{ item.status === 'REJECTED' ? '编辑并重提' : '编辑' }}</RouterLink>
            <button class="button button-small" @click="openClose(item)">关闭记录</button>
          </template>
        </div>
      </article>
      <nav v-if="result.page.totalPages > 1" class="pager" aria-label="记录分页">
        <button class="button button-small" :disabled="page <= 1" @click="load(page - 1)">上一页</button>
        <span>{{ page }} / {{ result.page.totalPages }}</span>
        <button class="button button-small" :disabled="page >= result.page.totalPages" @click="load(page + 1)">下一页</button>
      </nav>
    </template>
    <dialog ref="dialog" aria-labelledby="close-title" @cancel.prevent="cancel">
      <form autocomplete="off" @submit.prevent="confirmClose">
        <h2 id="close-title">关闭记录</h2>
        <p>关闭《{{ closing?.title }}》后无法恢复或编辑，相关活跃申请也会结束。</p>
        <label>关闭原因（仅本人和管理员可见）
          <textarea v-model="reason" :disabled="busy" required autofocus rows="3" minlength="2" maxlength="300" placeholder="例如：物品已自行找回" />
        </label>
        <div v-if="error" role="alert" class="error-banner">
          {{ error }}
          <RouterLink v-if="code === 401" class="text-link" to="/login?redirect=/me/items">重新登录</RouterLink>
          <button v-if="code === 409" class="button button-small" type="button" @click="cancel(); load(page)">重新载入</button>
        </div>
        <div class="actions">
          <button class="button" type="button" :disabled="busy" @click="cancel">取消</button>
          <button class="button danger" type="submit" :disabled="busy || code === 409">{{ busy ? '关闭中…' : '确认关闭' }}</button>
        </div>
      </form>
    </dialog>
  </section>
</template>

<style scoped>
.records { max-width: 940px; padding-block: 32px 96px; font-size: 14px; overflow-wrap: anywhere; }
.notice { background: var(--sage); color: var(--green-dark); padding: 14px; }
.toolbar, .badges, .actions, .pager { display: flex; align-items: center; flex-wrap: wrap; gap: 14px; }
.toolbar { margin: 12px 0 22px; }
.toolbar label, .actions small { margin-right: auto; }
select, textarea { padding: 10px; font: inherit; color: var(--ink); border: 1px solid var(--line); border-radius: 3px; background: white; }
select { margin-left: 6px; }
textarea { display: block; width: 100%; margin-top: 8px; resize: vertical; font-size: 16px; }
article, form { display: grid; gap: 12px; padding: clamp(16px, 3vw, 28px); background: var(--paper); line-height: 1.7; }
article { border: 1px solid var(--line); margin-bottom: 16px; border-radius: 4px; }
h2 { font: 600 21px/1.5 'Noto Serif SC', serif; }
.badges, small, .meta { font-size: 13px; color: #5c6258; }
.badges strong { color: var(--green); margin-left: auto; }
.badges .warning { color: #95391f; }
.description, .hints p { white-space: pre-wrap; overflow-wrap: anywhere; }
.hints { min-width: 0; padding: 12px 14px; background: var(--sage); border-radius: 4px; }
.hints summary { cursor: pointer; color: var(--green-dark); font-weight: 600; }
.hints p { margin-top: 8px; }
.actions { border-top: 1px solid var(--line); padding-top: 16px; justify-content: flex-end; }
.pager { justify-content: center; margin-top: 26px; }
.empty-state { gap: 16px; }
dialog { width: min(460px, 94%); padding: 0; color: var(--ink); border: 1px solid var(--line); border-radius: 5px; }
dialog::backdrop { background: #172a2080; }
.danger { background: #87351f; color: white; border-color: #87351f; }
button:disabled { opacity: .5; cursor: not-allowed; }
@media (max-width: 600px) {
  .actions small { width: 100%; }
  .actions, .badges, .toolbar { gap: 8px; }
  .actions { justify-content: flex-start; }
  .button-small { min-height: 40px; padding-inline: 10px; }
}
</style>
