<script setup lang="ts">
import { ref } from 'vue'
import { moderationApi } from '@/api/moderation'

const props = defineProps<{ itemId: string }>()
const emit = defineEmits<{ close: []; submitted: [] }>()
const reasonCode = ref('FALSE_INFO')
const description = ref('')
const loading = ref(false)
const error = ref('')

async function submit() {
  error.value = ''
  if (description.value.trim().length < 10) {
    error.value = '请填写至少 10 个字的具体说明'
    return
  }
  loading.value = true
  try {
    await moderationApi.reportItem(props.itemId, reasonCode.value, description.value)
    emit('submitted')
    emit('close')
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '举报提交失败'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="modal-backdrop" @click.self="emit('close')">
    <section class="modal-card" role="dialog" aria-modal="true" aria-labelledby="report-title">
      <button class="modal-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      <p class="eyebrow">CONTENT REPORT</p>
      <h2 id="report-title">举报这条记录</h2>
      <p class="muted-copy">请只陈述可核验的问题，不要在说明中填写个人敏感信息。</p>
      <label>问题类型
        <select v-model="reasonCode">
          <option value="FALSE_INFO">虚假信息</option><option value="PRIVACY">泄露隐私</option>
          <option value="SPAM">垃圾信息</option><option value="DUPLICATE">重复发布</option>
          <option value="INAPPROPRIATE">不当内容</option><option value="OTHER">其他</option>
        </select>
      </label>
      <label>具体说明
        <textarea v-model="description" maxlength="500" rows="5" placeholder="请说明你发现的问题（10–500 字）"></textarea>
      </label>
      <p v-if="error" class="error-banner">{{ error }}</p>
      <button class="button button-primary full-width" type="button" :disabled="loading" @click="submit">
        {{ loading ? '提交中…' : '提交举报' }}
      </button>
    </section>
  </div>
</template>
