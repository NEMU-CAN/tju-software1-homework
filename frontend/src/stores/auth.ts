import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { request } from '@/api/client'
import type { LoginResult, UserProfile } from '@/types/api'

const TOKEN_STORAGE_KEY = 'lost-found-token'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<UserProfile | null>(null)
  const loading = ref(false)
  const initialized = ref(false)
  let restorePromise: Promise<void> | null = null

  const isLoggedIn = computed(() => Boolean(user.value))
  const isAdmin = computed(() => user.value?.role === 'ADMIN')

  async function login(account: string, password: string) {
    loading.value = true
    try {
      const result = await request<LoginResult>('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ account, password }),
      })
      localStorage.setItem(TOKEN_STORAGE_KEY, result.accessToken)
      user.value = result.user
      initialized.value = true
    } finally {
      loading.value = false
    }
  }

  async function restore() {
    if (initialized.value) return
    if (restorePromise) return restorePromise

    restorePromise = (async () => {
      if (!localStorage.getItem(TOKEN_STORAGE_KEY)) {
        user.value = null
        initialized.value = true
        return
      }
      try {
        user.value = await request<UserProfile>('/auth/me')
      } catch {
        localStorage.removeItem(TOKEN_STORAGE_KEY)
        user.value = null
      } finally {
        initialized.value = true
        restorePromise = null
      }
    })()

    return restorePromise
  }

  async function logout() {
    try {
      await request<void>('/auth/logout', { method: 'POST' })
    } finally {
      localStorage.removeItem(TOKEN_STORAGE_KEY)
      user.value = null
      initialized.value = true
    }
  }

  return { user, loading, initialized, isLoggedIn, isAdmin, login, restore, logout }
})
