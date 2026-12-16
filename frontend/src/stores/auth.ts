import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { request } from '@/api/client'
import type { LoginResult, UserProfile } from '@/types/api'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<UserProfile | null>(null)
  const loading = ref(false)
  const isLoggedIn = computed(() => Boolean(user.value))
  const isAdmin = computed(() => user.value?.role === 'ADMIN')

  async function login(account: string, password: string) {
    loading.value = true
    try {
      const result = await request<LoginResult>('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ account, password }),
      })
      localStorage.setItem('lost-found-token', result.accessToken)
      user.value = result.user
    } finally {
      loading.value = false
    }
  }

  async function restore() {
    if (!localStorage.getItem('lost-found-token')) return
    try {
      user.value = await request<UserProfile>('/auth/me')
    } catch {
      localStorage.removeItem('lost-found-token')
    }
  }

  async function logout() {
    try {
      await request<void>('/auth/logout', { method: 'POST' })
    } finally {
      localStorage.removeItem('lost-found-token')
      user.value = null
    }
  }

  return { user, loading, isLoggedIn, isAdmin, login, restore, logout }
})
