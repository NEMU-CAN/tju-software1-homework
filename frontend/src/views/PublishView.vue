<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { catalogApi } from '@/api/catalog'
import { ApiError } from '@/api/client'
import { itemsApi, isFinal, itemError, type ItemInput, type OwnedItemDetail } from '@/api/items'
import LoadingState from '@/components/LoadingState.vue'
import type { Category } from '@/types/api'

const route = useRoute()
const router = useRouter()
const editing = computed(() => route.query.edit !== undefined)
const original = ref<OwnedItemDetail | null>(null)
const categories = ref<Category[]>([])
const places = ['图书馆', '第一食堂', '第二食堂', '第三教学楼', '操场', '篮球馆']
const loading = ref(true)
const saving = ref(false)
const blocked = ref('')
const error = ref('')
const code = ref(0)
let generation = 0

// datetime-local uses wall time; do not slice UTC strings directly.
function localTime(value: string) {
  const date = new Date(value)
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 19)
}

function fields(item: OwnedItemDetail | null): ItemInput {
  return {
    itemType: item?.itemType ?? (route.query.type === 'FOUND' ? 'FOUND' : 'LOST'), categoryId: item?.category.id ?? '',
    title: item?.title ?? '', publicDescription: item?.publicDescription ?? '',
    privateHints: item?.privateHints ?? '', locationText: item?.locationText ?? '',
    locationCode: item?.locationCode ?? null, contactPolicy: item?.contactPolicy ?? 'PLATFORM_ONLY',
    occurredStartAt: item ? localTime(item.occurredStartAt) : '',
    occurredEndAt: item ? localTime(item.occurredEndAt) : '',
  }
}
const form = ref(fields(null))
const resubmit = computed(() => original.value?.status === 'REJECTED')

function fail(reason: unknown) {
  error.value = itemError(reason)
  code.value = reason instanceof ApiError ? reason.status : 0
}

async function load() {
  const current = ++generation
  const id = route.query.edit
  loading.value = true
  saving.value = false
  blocked.value = error.value = ''
  code.value = 0
  original.value = null
  form.value = fields(null)
  try {
    if (editing.value && (typeof id !== 'string' || !id)) {
      blocked.value = '缺少有效的记录编号，请从我的记录进入编辑。'
      return
    }
    const [options, item] = await Promise.all([
      catalogApi.categories(), typeof id === 'string' ? itemsApi.forEdit(id) : null,
    ])
    if (current !== generation) return
    categories.value = options.filter(category => category.enabled)
    if (editing.value && !item) blocked.value = '记录不存在或不属于当前账号。'
    else if (item && isFinal(item.status)) blocked.value = '这条记录已结束，不能再编辑。'
    else if (!categories.value.length) blocked.value = '暂无可用分类，请稍后重试。'
    else {
      original.value = item
      form.value = fields(item)
      if (!categories.value.some(category => category.id === form.value.categoryId)) form.value.categoryId = ''
    }
  } catch (reason) {
    if (current === generation) {
      fail(reason)
      blocked.value = error.value
    }
  } finally {
    if (current === generation) loading.value = false
  }
}
watch(() => route.query.edit, load, { immediate: true })

async function submit() {
  if (loading.value || saving.value || blocked.value || (editing.value && !original.value)) return
  const current = generation
  const item = original.value
  const data = form.value
  code.value = 0
  error.value = ''
  const title = data.title.trim()
  const locationText = data.locationText.trim()
  const publicDescription = data.publicDescription.trim()
  const start = new Date(data.occurredStartAt)
  const end = new Date(data.occurredEndAt || data.occurredStartAt)
  if (title.length < 2) error.value = '标题至少需要 2 个字符。'
  else if (locationText.length < 2) error.value = '请填写至少 2 个字符的地点。'
  else if (publicDescription.length < 10) error.value = '公开描述至少需要 10 个字符。'
  else if (!(start <= end)) error.value = '结束时间不能早于开始时间。'
  if (error.value) return
  const input: ItemInput = {
    ...data, title, publicDescription, locationText, privateHints: data.privateHints?.trim() || null,
    locationCode: locationText === item?.locationText ? item.locationCode : null,
    occurredStartAt: start.toISOString(), occurredEndAt: end.toISOString(),
  }
  saving.value = true
  try {
    if (item) await itemsApi.update(item.id, input, item.version)
    else await itemsApi.create(input)
    if (current === generation && route.name === 'publish') {
      await router.replace({ name: 'my-items', state: { itemAction: resubmit.value ? 'resubmit' : item ? 'edit' : 'create' } })
    }
  } catch (reason) {
    if (current === generation) fail(reason)
  } finally {
    if (current === generation) saving.value = false
  }
}
</script>

<template>
  <section class="page-intro">
    <div class="container page-intro-inner">
      <div><p class="eyebrow">Campus lost &amp; found</p><h1>{{ editing ? '编辑记录' : '发布信息' }}</h1></div>
      <RouterLink class="text-link" to="/me/items">我的记录 →</RouterLink>
    </div>
  </section>
  <div class="container workspace">
    <LoadingState v-if="loading" />
    <div v-else-if="blocked" class="empty-state">
      <p role="alert" class="error-banner">{{ blocked }}</p>
      <RouterLink v-if="code === 401" class="button" :to="{ name: 'login', query: { redirect: route.fullPath } }">重新登录</RouterLink>
      <button v-else class="button" @click="load">重新载入</button>
    </div>
    <form v-else autocomplete="off" @submit.prevent="submit">
      <fieldset :disabled="saving">
        <section class="panel">
          <h2>公开信息</h2>
          <p>审核通过后可在广场展示。请勿填写手机号、学号、证件号码或完整的防伪特征。</p>
          <div class="pair modes" role="group" aria-label="记录类型">
            <label :class="{ selected: form.itemType === 'LOST' }"><input v-model="form.itemType" type="radio" name="itemType" value="LOST" />我遗失了</label>
            <label :class="{ selected: form.itemType === 'FOUND' }"><input v-model="form.itemType" type="radio" name="itemType" value="FOUND" />我拾获了</label>
          </div>
          <label>标题<input v-model="form.title" required minlength="2" maxlength="80" placeholder="例如：深蓝色折叠伞" /></label>
          <div class="pair">
            <label>物品分类<select v-model="form.categoryId" required>
              <option disabled value="">请选择分类</option>
              <option v-for="cat in categories" :key="cat.id" :value="cat.id">{{ cat.name }}</option>
            </select></label>
            <label>{{ form.itemType === 'FOUND' ? '拾获' : '遗失' }}地点<input v-model="form.locationText" required minlength="2" maxlength="120" list="places" placeholder="选择或输入具体地点" /></label>
            <datalist id="places"><option v-for="place in places" :key="place" :value="place" /></datalist>
          </div>
          <div class="pair">
            <label>发生时间（当地时间）<input v-model="form.occurredStartAt" type="datetime-local" required step="1" /></label>
            <label>结束时间（选填）<input v-model="form.occurredEndAt" type="datetime-local" step="1" /></label>
          </div>
          <p>时间不确定时可填写区间。只填发生时间，表示一个时间点。</p>
          <label>公开描述<textarea v-model="form.publicDescription" required rows="5" minlength="10" maxlength="1000" placeholder="描述颜色、大小、外观及经过，至少 10 个字符。" /><small>{{ form.publicDescription.length }} / 1000</small></label>
        </section>
        <aside>
          <p v-if="resubmit" class="error-banner">驳回原因：{{ original?.reviewNote || '未提供' }}。修改提交后将重新审核。</p>
          <p v-if="original?.visibilityStatus === 'HIDDEN'" class="error-banner">此记录已隐藏，编辑不会解除隐藏。</p>
          <section class="panel private">
            <h2>私密核验</h2>
            <p>仅你和管理员可见。留下一两处独特细节，用于核实认领人，不会出现在广场。</p>
            <label>私密核验线索（选填）<textarea v-model="form.privateHints" maxlength="500" rows="5" placeholder="例如：伞柄内侧的刻字" /><small>{{ form.privateHints?.length || 0 }} / 500</small></label>
          </section>
          <section class="panel">
            <label>联系偏好<select v-model="form.contactPolicy">
              <option value="PLATFORM_ONLY">仅站内联系</option><option value="AFTER_APPROVAL">认领通过后再联系</option>
            </select></label>
            <p>当前版本仅使用站内通知，不披露联系方式。</p>
            <div v-if="error" class="error-banner" role="alert">
              {{ error }}
              <RouterLink v-if="code === 401" class="text-link" :to="{ name: 'login', query: { redirect: route.fullPath } }">重新登录</RouterLink>
              <button v-if="code === 409" class="button button-small" type="button" @click="load">放弃修改并重新载入</button>
            </div>
            <button type="submit" class="button button-primary full-width">{{ saving ? '提交中…' : resubmit ? '修改并重新提交审核' : editing ? '保存修改' : '提交审核' }}</button>
            <RouterLink class="text-link" to="/me/items">取消并返回我的记录</RouterLink>
          </section>
        </aside>
      </fieldset>
    </form>
  </div>
</template>

<style scoped>
.workspace { padding-block: 36px 90px; overflow-wrap: anywhere; }
fieldset, .pair, .panel, aside, label { display: grid; gap: 16px; min-width: 0; }
fieldset { border: 0; padding: 0; margin: 0; grid-template-columns: minmax(0, 1.85fr) minmax(300px, 1fr); align-items: start; gap: 24px; }
.panel { padding: clamp(18px, 3vw, 32px); background: var(--paper); border: 1px solid var(--line); border-radius: 4px; }
.private { background: var(--sage); border-color: #bdcbb7; }
h2 { font: 600 21px 'Noto Serif SC', serif; }
.panel p, small { color: #565e51; font-size: 13px; line-height: 1.75; }
small { text-align: right; font-weight: 400; }
.pair { grid-template-columns: repeat(2, minmax(0, 1fr)); }
label { gap: 8px; font-size: 14px; font-weight: 600; }
input:not([type=radio]), select, textarea, .modes label { width: 100%; min-width: 0; min-height: 44px; padding: 10px 12px; color: var(--ink); background: white; border: 1px solid var(--line); border-radius: 3px; font-family: inherit; font-weight: 400; font-size: 16px; line-height: 1.6; scroll-margin-block: 100px; }
textarea { resize: vertical; }
.modes label { display: flex; align-items: center; cursor: pointer; accent-color: var(--green); }
.modes .selected { background: var(--sage); border-color: var(--green); color: var(--green-dark); }
:focus-visible { outline: 2px solid var(--green); outline-offset: 2px; }
.panel a { text-align: center; }
.empty-state { gap: 20px; }
button:disabled { opacity: .65; cursor: wait; }
@media (max-width: 950px) { fieldset { grid-template-columns: minmax(0, 1fr); } }
@media (max-width: 600px) { .pair:not(.modes) { grid-template-columns: minmax(0, 1fr); } .modes { gap: 8px; } .modes label { padding-inline: 5px; font-size: 14px; } }
</style>
