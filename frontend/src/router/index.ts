import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '@/views/HomeView.vue'
import ItemsView from '@/views/ItemsView.vue'
import ItemDetailView from '@/views/ItemDetailView.vue'
import LoginView from '@/views/LoginView.vue'
import ModulePlaceholderView from '@/views/ModulePlaceholderView.vue'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    { path: '/items', name: 'items', component: ItemsView },
    { path: '/items/:id', name: 'item-detail', component: ItemDetailView, props: true },
    { path: '/login', name: 'login', component: LoginView },
    {
      path: '/publish',
      name: 'publish',
      component: ModulePlaceholderView,
      meta: { requiresAuth: true },
      props: { moduleName: '发布失物信息', owner: '成员 2 · 发布与个人记录', milestone: 'P0 · 核心闭环' },
    },
    {
      path: '/me/items',
      name: 'my-items',
      component: ModulePlaceholderView,
      meta: { requiresAuth: true },
      props: { moduleName: '我的记录', owner: '成员 2 · 发布与个人记录', milestone: 'P0 · 核心闭环' },
    },
    {
      path: '/me/claims',
      name: 'my-claims',
      component: ModulePlaceholderView,
      meta: { requiresAuth: true },
      props: { moduleName: '我的认领', owner: '成员 3 · 认领与通知', milestone: 'P0 · 核心闭环' },
    },
    {
      path: '/admin',
      name: 'admin',
      component: ModulePlaceholderView,
      meta: { requiresAuth: true, requiresAdmin: true },
      props: { moduleName: '管理工作台', owner: '成员 4 · 管理与相似推荐', milestone: 'P0/P1 · 审核与治理' },
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (!auth.initialized) {
    await auth.restore()
  }
  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && !auth.isAdmin) {
    return { name: 'home' }
  }
  return true
})

export default router
