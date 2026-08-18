import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
    },
    {
      path: '/',
      component: () => import('../layouts/AppLayout.vue'),
      redirect: '/issues',
      children: [
        {
          path: 'issues',
          name: 'issues',
          component: () => import('../views/IssueListView.vue'),
          meta: { title: '问题列表' },
        },
        {
          path: 'issues/:id',
          name: 'issue-detail',
          component: () => import('../views/IssueDetailView.vue'),
          meta: { title: '问题详情' },
        },
        {
          path: 'users',
          name: 'users',
          component: () => import('../views/UserManageView.vue'),
          meta: { title: '用户管理', roles: [1] },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('../views/ProfileView.vue'),
          meta: { title: '个人中心' },
        },
      ],
    },
  ],
})

/** 登录守卫：直接读 localStorage，避免与 pinia/api 的循环依赖 */
router.beforeEach((to) => {
  const token = localStorage.getItem('token')
  const user = JSON.parse(localStorage.getItem('user') || 'null')
  if (!token && to.path !== '/login') {
    return { path: '/login' }
  }
  if (token && to.path === '/login') {
    return { path: '/' }
  }
  const roles = to.meta.roles as number[] | undefined
  if (roles && (!user || !roles.includes(user.role))) {
    return { path: '/' }
  }
})

export default router
