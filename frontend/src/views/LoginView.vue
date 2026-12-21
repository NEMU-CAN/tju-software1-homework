<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const form = reactive({ account: 'demo_chen', password: 'Demo123!' })
const error = ref('')

async function submit() {
  error.value = ''
  try {
    await auth.login(form.account, form.password)
    await router.push(String(route.query.redirect ?? '/'))
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '登录失败'
  }
}
</script>

<template>
  <section class="login-page">
    <div class="login-card">
      <div class="login-intro">
        <p class="eyebrow">Account Sign-In</p>
        <h1>登录寻物记</h1>
        <p>课程演示环境使用预置虚构账号，登录成功后签发受保护的访问令牌。</p>
      </div>
      <form @submit.prevent="submit">
        <label>演示账号<input v-model="form.account" autocomplete="username" /></label>
        <label>演示密码<input v-model="form.password" type="password" autocomplete="current-password" /></label>
        <div v-if="error" class="error-banner">{{ error }}</div>
        <button class="button button-primary full-width" :disabled="auth.loading" type="submit">
          {{ auth.loading ? '正在登录…' : '登录' }}
        </button>
      </form>
      <div class="demo-accounts">
        <span>可用账号</span>
        <code>demo_chen</code><code>demo_zhou</code><code>demo_lin</code><code>demo_wu</code><code>admin_demo</code>
      </div>
    </div>
  </section>
</template>
