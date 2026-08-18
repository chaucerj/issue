import { createRouter, createWebHistory } from 'vue-router'

// 底座占位路由：登录/列表/详情/用户管理在阶段 2/5 落地
const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'home',
      component: () => import('../views/HomeView.vue'),
    },
  ],
})

export default router
