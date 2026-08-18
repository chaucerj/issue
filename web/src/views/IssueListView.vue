<template>
  <div>
    <div class="toolbar">
      <span class="count">共 {{ total }} 条</span>
      <el-button v-if="auth.isInspector" type="primary" @click="dialogVisible = true">登记问题</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="title" label="主题" min-width="220" show-overflow-tooltip />
      <el-table-column label="严重程度" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="SEVERITY_MAP[row.severity].type">{{ SEVERITY_MAP[row.severity].label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="STATUS_MAP[row.status].type">{{ STATUS_MAP[row.status].label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="超期" width="70" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.overdue" type="danger" effect="dark">超期</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="inspectorName" label="检查人" width="100" />
      <el-table-column prop="assigneeName" label="整改人" width="100" />
      <el-table-column prop="deadline" label="整改时限" width="110" />
      <el-table-column label="创建时间" width="160">
        <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="更新时间" width="160">
        <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      layout="total, sizes, prev, pager, next"
      :total="total"
      :current-page="page"
      :page-size="size"
      :page-sizes="[10, 20, 50]"
      @current-change="(p: number) => { page = p; load() }"
      @size-change="(s: number) => { size = s; page = 1; load() }"
    />

    <IssueFormDialog v-model="dialogVisible" @success="reload" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { pageIssues } from '../api/issue'
import IssueFormDialog from '../components/IssueFormDialog.vue'
import { useAuthStore } from '../stores/auth'
import { SEVERITY_MAP, STATUS_MAP, type IssueListItem } from '../types'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<IssueListItem[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const dialogVisible = ref(false)

const formatTime = (iso?: string) => (iso ? iso.replace('T', ' ').slice(0, 19) : '')

const load = async () => {
  loading.value = true
  try {
    const data = await pageIssues({ page: page.value, size: size.value })
    rows.value = data.records
    total.value = data.total
  } catch {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

const reload = () => {
  page.value = 1
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.count {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
