<template>
  <el-card class="profile" header="个人中心">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="80px" class="form">
      <el-form-item label="角色">
        <el-tag :type="auth.user?.role === 1 ? 'danger' : 'primary'">{{ ROLE_MAP[auth.user?.role ?? 0] }}</el-tag>
        <span class="role-hint">角色由检查人在用户管理中分配，不可自行修改</span>
      </el-form-item>
      <el-form-item label="用户名" prop="username">
        <el-input v-model="form.username" maxlength="50" placeholder="3-50 位" />
      </el-form-item>
      <el-form-item label="姓名" prop="realName">
        <el-input v-model="form.realName" maxlength="50" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </el-form-item>
    </el-form>
  </el-card>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { updateProfile } from '../api/auth'
import { useAuthStore } from '../stores/auth'
import { ROLE_MAP } from '../types'

const auth = useAuthStore()
const formRef = ref<FormInstance>()
const saving = ref(false)
const form = reactive({ username: '', realName: '' })

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 50, message: '3-50 位', trigger: 'blur' },
  ],
}

onMounted(() => {
  form.username = auth.user?.username ?? ''
  form.realName = auth.user?.realName ?? ''
})

const save = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    await updateProfile({ username: form.username, realName: form.realName })
    await auth.refreshUser()
    ElMessage.success('已保存')
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.profile {
  max-width: 520px;
}
.role-hint {
  margin-left: 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
