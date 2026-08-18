<template>
  <div>
    <el-form inline class="filter">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="用户名/姓名" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="角色">
        <el-select v-model="query.role" placeholder="全部" clearable style="width: 120px">
          <el-option v-for="(opt, code) in ROLE_MAP" :key="code" :label="opt.label" :value="Number(code)" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <div class="toolbar">
      <el-button type="primary" @click="openCreate">新增用户</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="username" label="用户名" min-width="120" />
      <el-table-column prop="realName" label="姓名" min-width="120" />
      <el-table-column label="角色" width="100">
        <template #default="{ row }">
          <el-tag :type="ROLE_MAP[row.role]?.type ?? 'primary'">{{ ROLE_MAP[row.role]?.label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" min-width="170">
        <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="230" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="warning" @click="onResetPassword(row)">重置密码</el-button>
          <el-button link type="danger" @click="onDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      layout="total, sizes, prev, pager, next"
      :total="total"
      :current-page="query.page"
      :page-size="query.size"
      :page-sizes="[10, 20, 50]"
      @current-change="(p: number) => { query.page = p; load() }"
      @size-change="(s: number) => { query.size = s; query.page = 1; load() }"
    />

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑用户' : '新增用户'" width="440px" @closed="resetForm">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="80px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="editing" placeholder="3-50 位" />
        </el-form-item>
        <el-form-item v-if="!editing" label="初始密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="6-64 位" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" maxlength="50" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-radio-group v-model="form.role">
            <el-radio v-for="(opt, code) in ROLE_MAP" :key="code" :value="Number(code)">{{ opt.label }}</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { createUser, deleteUser, pageUsers, resetPassword, updateUser } from '../api/user'
import { ROLE_MAP, type UserDTO } from '../types'
import { formatTime } from '../utils/format'

const loading = ref(false)
const saving = ref(false)
const rows = ref<UserDTO[]>([])
const total = ref(0)
const query = reactive({ page: 1, size: 10, keyword: '', role: undefined as number | undefined })

const dialogVisible = ref(false)
const editing = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({ id: 0, username: '', password: '', realName: '', role: 2 })

const formRules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 50, message: '3-50 位', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 6, max: 64, message: '6-64 位', trigger: 'blur' },
  ],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
}

const load = async () => {
  loading.value = true
  try {
    const data = await pageUsers({ ...query, keyword: query.keyword || undefined })
    rows.value = data.records
    total.value = data.total
  } catch {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

const search = () => {
  query.page = 1
  load()
}

const resetQuery = () => {
  query.keyword = ''
  query.role = undefined
  search()
}

const openCreate = () => {
  editing.value = false
  dialogVisible.value = true
}

const openEdit = (row: UserDTO) => {
  editing.value = true
  Object.assign(form, { id: row.id, username: row.username, password: '', realName: row.realName || '', role: row.role })
  dialogVisible.value = true
}

const resetForm = () => {
  formRef.value?.resetFields()
}

const save = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    if (editing.value) {
      await updateUser(form.id, { realName: form.realName, role: form.role })
      ElMessage.success('已保存')
    } else {
      await createUser({ username: form.username, password: form.password, realName: form.realName, role: form.role })
      ElMessage.success('已创建')
    }
    dialogVisible.value = false
    load()
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

const onResetPassword = async (row: UserDTO) => {
  const confirmed = await ElMessageBox.confirm(
    `确定将「${row.realName || row.username}」的密码重置为 123456 吗？`, '重置密码', { type: 'warning' },
  ).then(() => true).catch(() => false)
  if (!confirmed) return
  await resetPassword(row.id)
  ElMessage.success('密码已重置为 123456')
}

const onDelete = async (row: UserDTO) => {
  const confirmed = await ElMessageBox.confirm(
    `确定删除用户「${row.realName || row.username}」吗？`, '删除用户', { type: 'warning' },
  ).then(() => true).catch(() => false)
  if (!confirmed) return
  await deleteUser(row.id)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<style scoped>
.filter {
  margin-bottom: 4px;
}
.toolbar {
  margin-bottom: 12px;
}
.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
