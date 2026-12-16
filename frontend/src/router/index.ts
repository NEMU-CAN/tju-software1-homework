import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '@/views/HomeView.vue'
import ItemsView from '@/views/ItemsView.vue'
import ItemDetailView from '@/views/ItemDetailView.vue'
import LoginView from '@/views/LoginView.vue'
import ModulePlaceholderView from '@/views/ModulePlaceholderView.vue'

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
      props: { moduleName: '发布失物信息', owner: '前端表单 + 后端记录写入', milestone: 'P0 · 第 3 周' },
    },
    {
      path: '/me/items',
      name: 'my-items',
      component: ModulePlaceholderView,
      props: { moduleName: '我的记录', owner: '用户中心小组', milestone: 'P0 · 第 3 周' },
    },
    {
      path: '/me/claims',
      name: 'my-claims',
      component: ModulePlaceholderView,
      props: { moduleName: '我的认领', owner: '认领流程小组', milestone: 'P0 · 第 4 周' },
    },
    {
      path: '/admin',
      name: 'admin',
      component: ModulePlaceholderView,
      props: { moduleName: '管理工作台', owner: '管理与审核小组', milestone: 'P1 · 第 4 周' },
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

export default router
