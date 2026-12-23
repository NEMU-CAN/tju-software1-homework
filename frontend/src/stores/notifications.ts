import { ref } from 'vue'
import { defineStore } from 'pinia'
import { notificationsApi } from '@/api/notifications'
import type { NotificationItem } from '@/types/api'

export const useNotificationStore = defineStore('notifications', () => {
  const items = ref<NotificationItem[]>([])
  const unreadCount = ref(0)
  const loading = ref(false)
  const error = ref('')
  let requestSequence = 0

  async function refresh() {
    const sequence = ++requestSequence
    loading.value = true
    error.value = ''
    try {
      const result = await notificationsApi.list({ page: 1, size: 20 })
      if (sequence !== requestSequence) return
      items.value = result.content
      unreadCount.value = result.unreadCount
    } catch (reason) {
      if (sequence === requestSequence) {
        error.value = reason instanceof Error ? reason.message : '通知加载失败'
      }
    } finally {
      if (sequence === requestSequence) loading.value = false
    }
  }

  async function markRead(id: string) {
    await notificationsApi.markRead(id)
    const target = items.value.find((item) => item.id === id)
    if (target && !target.isRead) {
      target.isRead = true
      unreadCount.value = Math.max(0, unreadCount.value - 1)
    }
  }

  function reset() {
    requestSequence += 1
    items.value = []
    unreadCount.value = 0
    loading.value = false
    error.value = ''
  }

  return { items, unreadCount, loading, error, refresh, markRead, reset }
})
