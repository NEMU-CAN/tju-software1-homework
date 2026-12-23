<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { claimsApi } from '@/api/claims'
import type { ClaimDetail, ItemDetail } from '@/types/api'

const props = defineProps<{ item: ItemDetail }>()
const emit = defineEmits<{ close: []; success: [claim: ClaimDetail] }>()

const proofNote = ref('')
const submitting = ref(false)
const error = ref('')

const noteLength = computed(() => proofNote.value.trim().length)
const canSubmit = computed(() => noteLength.value >= 20 && noteLength.value <= 800 && !submitting.value)

async function submit() {
  error.value = ''
  if (noteLength.value < 20 || noteLength.value > 800) {
    error.value = '核验说明需为 20–800 个字符'
    return
  }
  submitting.value = true
  try {
    const claim = await claimsApi.apply(props.item.id, { proofNote: proofNote.value.trim() })
    emit('success', claim)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '提交失败，请稍后再试'
  } finally {
    submitting.value = false
  }
}

function close() {
  if (!submitting.value) emit('close')
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') close()
}

onMounted(() => document.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => document.removeEventListener('keydown', onKeydown))
</script>

<template>
  <Teleport to="body">
    <div class="claim-modal-backdrop" @click.self="close">
      <div class="claim-modal" role="dialog" aria-modal="true" aria-labelledby="claim-modal-title">
        <header class="claim-modal-head">
          <div>
            <p class="eyebrow">Ownership proof</p>
            <h2 id="claim-modal-title">提交认领申请</h2>
            <p class="claim-modal-target">{{ item.title }}</p>
          </div>
          <button class="claim-modal-close" type="button" aria-label="关闭" @click="close">×</button>
        </header>

        <form class="claim-modal-body" @submit.prevent="submit">
          <div class="privacy-callout claim-modal-callout">
            <strong>隐私提醒</strong>
            <p>
              请只填写只有失主或记录发布者可能知道的物品特征，不要填写证件号、电话或住址。
              核验说明仅申请人、该记录发布者和管理员可见，不会出现在公开页面。
            </p>
          </div>

          <label class="claim-note-label" for="claim-proof-note">
            核验说明（20–800 字）
            <textarea
              id="claim-proof-note"
              v-model="proofNote"
              rows="6"
              maxlength="800"
              :disabled="submitting"
              placeholder="例如：遗失时间、地点、物品细节、只有失主知道的特征……"
            ></textarea>
          </label>
          <div class="claim-note-meta">
            <span>提交后将由记录发布者或管理员人工核验。</span>
            <span :class="{ invalid: noteLength > 0 && noteLength < 20 }">{{ noteLength }} / 800</span>
          </div>

          <div v-if="error" class="error-banner">{{ error }}</div>

          <div class="claim-modal-actions">
            <button class="button button-ghost" type="button" :disabled="submitting" @click="close">取消</button>
            <button class="button button-primary" type="submit" :disabled="!canSubmit">
              {{ submitting ? '正在提交…' : '提交申请' }}
            </button>
          </div>
        </form>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.claim-modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: grid;
  place-items: center;
  padding: 20px;
  background: rgba(37, 40, 35, .45);
}
.claim-modal {
  width: min(640px, 100%);
  max-height: calc(100vh - 40px);
  overflow-y: auto;
  border: 1px solid var(--ink);
  border-radius: 4px;
  background: var(--paper);
  box-shadow: 0 24px 60px rgba(37, 40, 35, .28);
}
.claim-modal-head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 24px 26px 18px;
  border-bottom: 1px solid var(--line);
}
.claim-modal-head h2 { margin: 8px 0 6px; font: 700 26px 'Noto Serif SC', serif; }
.claim-modal-target { color: var(--muted); font-size: 13px; }
.claim-modal-close {
  align-self: start;
  width: 34px;
  height: 34px;
  border: 1px solid var(--line);
  border-radius: 50%;
  background: transparent;
  color: var(--muted);
  font-size: 22px;
  line-height: 1;
  cursor: pointer;
}
.claim-modal-close:hover { color: var(--ink); border-color: var(--ink); }
.claim-modal-body { display: grid; gap: 16px; padding: 22px 26px 26px; }
.claim-modal-callout { margin-top: 0; }
.claim-note-label { display: grid; gap: 8px; font-size: 13px; font-weight: 600; }
.claim-note-label textarea {
  width: 100%;
  padding: 12px;
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--white);
  color: var(--ink);
  font: inherit;
  line-height: 1.7;
  resize: vertical;
}
.claim-note-label textarea:focus { outline: none; border-color: var(--green); }
.claim-note-meta {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: -8px;
  color: var(--muted);
  font-size: 12px;
}
.claim-note-meta span:last-child { flex: none; }
.claim-note-meta .invalid { color: var(--amber); }
.claim-modal-actions { display: flex; justify-content: flex-end; gap: 10px; }
.claim-modal-actions .button { min-width: 112px; }
</style>
