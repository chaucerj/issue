<template>
  <el-container class="layout">
    <el-aside width="200px" class="aside">
      <div class="brand">问题闭环管理</div>
      <el-menu router :default-active="route.path" class="menu">
        <el-menu-item index="/issues">问题列表</el-menu-item>
        <el-menu-item v-if="auth.isInspector" index="/users">用户管理</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <span class="page-title">{{ route.meta.title }}</span>
        <div class="user-area">
          <el-tag :type="ROLE_MAP[auth.user?.role ?? 0]?.type ?? 'primary'" size="small">{{ ROLE_MAP[auth.user?.role ?? 0]?.label }}</el-tag>
          <el-dropdown @command="onCommand">
            <span class="user-name">{{ auth.displayName }}</span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="password">修改密码</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
    <ChangePasswordDialog v-model="pwdVisible" />
  </el-container>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '../stores/auth'
import { ROLE_MAP } from '../types'
import ChangePasswordDialog from '../components/ChangePasswordDialog.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const pwdVisible = ref(false)

const onCommand = async (command: string) => {
  if (command === 'profile') {
    router.push('/profile')
  } else if (command === 'password') {
    pwdVisible.value = true
  } else if (command === 'logout') {
    const confirmed = await ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' })
      .then(() => true).catch(() => false)
    if (!confirmed) return
    await auth.logout()
    router.push('/login')
  }
}
</script>

<style scoped>
.layout {
  height: 100%;
}
.aside {
  border-right: 1px solid var(--el-border-color-light);
}
.brand {
  height: 60px;
  line-height: 60px;
  text-align: center;
  font-weight: 600;
  font-size: 16px;
}
.menu {
  border-right: none;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--el-border-color-light);
}
.page-title {
  font-weight: 600;
}
.user-area {
  display: flex;
  align-items: center;
  gap: 10px;
}
.user-name {
  cursor: pointer;
  color: var(--el-color-primary);
}
</style>
