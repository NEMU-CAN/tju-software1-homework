<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useNotificationStore } from '@/stores/notifications'
import type { NotificationItem } from '@/types/api'

const auth = useAuthStore()
const notifications = useNotificationStore()
const router = useRouter()

const isOpen = ref(false)
const root = ref<HTMLElement | null>(null)
let pollTimer: number | undefined

const timeFormatter = new Intl.DateTimeFormat('zh-CN', {
  month: 'short',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

function formatTime(value: string) {
  return timeFormatter.format(new Date(value))
}

function stopPolling() {
  if (pollTimer !== undefined) {
    window.clearInterval(pollTimer)
    pollTimer = undefined
  }
}

function startPolling() {
  stopPolling()
  if (!auth.isLoggedIn) return
  void notifications.refresh()
  pollTimer = window.setInterval(() => {
    void notifications.refresh()
  }, 60_000)
}

function togglePanel() {
  isOpen.value = !isOpen.value
  if (isOpen.value) {
    void notifications.refresh()
  }
}

function closeOnOutsideClick(event: MouseEvent) {
  if (!isOpen.value || !root.value) return
  if (!root.value.contains(event.target as Node)) {
    isOpen.value = false
  }
}

async function openNotification(notification: NotificationItem) {
  isOpen.value = false
  try {
    await notifications.markRead(notification.id)
  } catch {
    // 标记已读失败不阻断跳转，下一次刷新会重新同步未读数
  }
  if (notification.targetType === 'CLAIM') {
    await router.push('/me/claims')
  } else if (notification.targetType === 'ITEM') {
    await router.push('/me/items')
  } else if (notification.targetType === 'REPORT' && auth.isAdmin) {
    await router.push('/admin')
  }
}

onMounted(() => {
  startPolling()
  document.addEventListener('click', closeOnOutsideClick)
})

onBeforeUnmount(() => {
  stopPolling()
  document.removeEventListener('click', closeOnOutsideClick)
})

watch(() => auth.isLoggedIn, (loggedIn) => {
  if (loggedIn) {
    startPolling()
  } else {
    stopPolling()
    isOpen.value = false
    notifications.reset()
  }
})
</script>

<template>
  <div v-if="auth.isLoggedIn" ref="root" class="notification-wrap">
    <button
      class="notification-button"
      type="button"
      aria-label="站内通知"
      :aria-expanded="isOpen"
      @click="togglePanel"
    >
      <svg viewBox="0 0 24 24" width="19" height="19" aria-hidden="true">
        <path
          fill="currentColor"
          d="M12 22a2.5 2.5 0 0 0 2.45-2h-4.9A2.5 2.5 0 0 0 12 22Zm6.5-6V10a6.5 6.5 0 1 0-13 0v6L4 18v1.2h16V18l-1.5-2Z"
        />
      </svg>
      <span v-if="notifications.unreadCount > 0" class="notification-badge">
        {{ notifications.unreadCount > 99 ? '99+' : notifications.unreadCount }}
      </span>
    </button>

    <div v-if="isOpen" class="notification-panel">
      <header class="notification-panel-head">
        <strong>站内通知</strong>
        <button class="text-button" type="button" @click="notifications.refresh()">刷新</button>
      </header>
      <div v-if="notifications.error" class="error-banner notification-error">{{ notifications.error }}</div>
      <p v-else-if="notifications.loading && !notifications.items.length" class="notification-empty">正在加载通知…</p>
      <p v-else-if="!notifications.items.length" class="notification-empty">暂时没有新通知</p>
      <ul v-else class="notification-list">
        <li v-for="notification in notifications.items" :key="notification.id">
          <button
            class="notification-item"
            :class="{ unread: !notification.isRead }"
            type="button"
            @click="openNotification(notification)"
          >
            <span class="notification-dot" :class="{ visible: !notification.isRead }"></span>
            <span class="notification-body">
              <strong>{{ notification.title }}</strong>
              <small>{{ notification.content }}</small>
              <time>{{ formatTime(notification.createdAt) }}</time>
            </span>
          </button>
        </li>
      </ul>
      <footer class="notification-panel-foot">
        <RouterLink class="text-link" to="/me/claims" @click="isOpen = false">前往我的认领</RouterLink>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.notification-wrap { position: relative; }
.notification-button {
  position: relative;
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 50%;
  background: var(--paper);
  color: var(--ink);
  cursor: pointer;
}
.notification-button:hover { border-color: var(--green); color: var(--green); }
.notification-badge {
  position: absolute;
  top: -5px;
  right: -5px;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 99px;
  background: var(--amber);
  color: var(--white);
  font-size: 10px;
  font-weight: 700;
  line-height: 18px;
  text-align: center;
}
.notification-panel {
  position: absolute;
  top: 46px;
  right: 0;
  z-index: 40;
  width: min(380px, calc(100vw - 40px));
  border: 1px solid var(--ink);
  border-radius: 4px;
  background: var(--paper);
  box-shadow: 0 18px 40px rgba(37, 40, 35, .16);
}
.notification-panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  border-bottom: 1px solid var(--line);
  font-size: 14px;
}
.notification-error { margin: 12px 16px; }
.notification-empty { padding: 26px 16px; color: var(--muted); font-size: 13px; text-align: center; }
.notification-list { max-height: 360px; margin: 0; padding: 0; overflow-y: auto; list-style: none; }
.notification-list li + li { border-top: 1px solid var(--line); }
.notification-item {
  display: flex;
  gap: 9px;
  width: 100%;
  padding: 13px 16px;
  border: 0;
  background: transparent;
  text-align: left;
  cursor: pointer;
}
.notification-item:hover { background: var(--canvas); }
.notification-dot {
  width: 7px;
  height: 7px;
  margin-top: 6px;
  flex: none;
  border-radius: 50%;
}
.notification-dot.visible { background: var(--amber); }
.notification-body { display: grid; gap: 3px; min-width: 0; }
.notification-body strong { font-size: 13px; }
.notification-body small { color: var(--muted); font-size: 12px; line-height: 1.6; }
.notification-body time { color: var(--muted); font-size: 11px; }
.notification-item.unread .notification-body strong { color: var(--green-dark); }
.notification-panel-foot { padding: 11px 16px; border-top: 1px solid var(--line); font-size: 13px; }
</style>
