import { defineStore } from 'pinia'
import { login as loginApi, logout as logoutApi, me as meApi } from '../api/auth'
import type { UserDTO } from '../types'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('token') || '',
    user: JSON.parse(localStorage.getItem('user') || 'null') as UserDTO | null,
  }),
  getters: {
    isLoggedIn: (s) => !!s.token,
    isInspector: (s) => s.user?.role === 1,
    displayName: (s) => s.user?.realName || s.user?.username || '',
  },
  actions: {
    async login(username: string, password: string) {
      const data = await loginApi(username, password)
      this.token = data.token
      this.user = data.user
      localStorage.setItem('token', data.token)
      localStorage.setItem('user', JSON.stringify(data.user))
    },
    async logout() {
      try {
        await logoutApi()
      } catch {
        // 服务端注销失败也继续清本地
      }
      this.clear()
    },
    /** 拉取最新个人信息（个人中心保存后刷新本地缓存） */
    async refreshUser() {
      this.user = await meApi()
      localStorage.setItem('user', JSON.stringify(this.user))
    },
    clear() {
      this.token = ''
      this.user = null
      localStorage.removeItem('token')
      localStorage.removeItem('user')
    },
  },
})
