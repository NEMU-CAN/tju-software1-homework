<script setup lang="ts">
import { onMounted } from 'vue'
import { RouterLink, RouterView, useRouter } from 'vue-router'
import NotificationBell from '@/components/NotificationBell.vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

onMounted(auth.restore)

async function signOut() {
  await auth.logout()
  await router.push('/')
}
</script>

<template>
  <div class="app-shell">
    <header class="site-header">
      <div class="container header-inner">
        <RouterLink class="brand" to="/" aria-label="寻物记首页">
          <span class="brand-mark">寻</span>
          <span>
            <strong>寻物记</strong>
            <small>Campus Lost & Found</small>
          </span>
        </RouterLink>

        <nav class="desktop-nav" aria-label="主要导航">
          <RouterLink to="/items">失物广场</RouterLink>
          <RouterLink to="/publish">发布信息</RouterLink>
          <RouterLink to="/me/items">我的记录</RouterLink>
          <RouterLink to="/me/claims">我的认领</RouterLink>
          <RouterLink v-if="auth.isAdmin" to="/admin">管理台</RouterLink>
        </nav>

        <div class="account-actions">
          <NotificationBell />
          <template v-if="auth.user">
            <span class="user-chip">{{ auth.user.displayName }}</span>
            <button class="text-button" type="button" @click="signOut">退出</button>
          </template>
          <RouterLink v-else class="button button-small button-ghost" to="/login">演示登录</RouterLink>
        </div>
      </div>
    </header>

    <main>
      <RouterView />
    </main>

    <footer class="site-footer">
      <div class="container footer-inner">
        <div>
          <strong>寻物记</strong>
          <p>让遗失的信息更容易被看见，让每次认领都有依据。</p>
        </div>
        <span>课程项目原型 · 所有展示数据均为虚构</span>
      </div>
    </footer>

    <nav class="mobile-nav" aria-label="移动端导航">
      <RouterLink to="/">首页</RouterLink>
      <RouterLink to="/items">广场</RouterLink>
      <RouterLink class="mobile-publish" to="/publish">＋</RouterLink>
      <RouterLink to="/me/claims">认领</RouterLink>
      <RouterLink to="/me/items">我的</RouterLink>
    </nav>
  </div>
</template>
