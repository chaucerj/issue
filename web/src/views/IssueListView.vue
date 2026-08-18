<template>
  <div>
    <el-tabs v-model="activeTab" class="tabs" @tab-change="onTabChange">
      <el-tab-pane label="全部" name="all" />
      <el-tab-pane label="待接收" name="1" />
      <el-tab-pane label="整改中" name="2" />
      <el-tab-pane label="待验证" name="3" />
      <el-tab-pane label="已关闭" name="4" />
    </el-tabs>

    <el-form inline class="filter">
      <el-form-item label="关键字">
        <el-input v-model="query.keyword" placeholder="主题 / 描述" clearable style="width: 180px" @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="严重程度">
        <el-select v-model="query.severity" placeholder="全部" clearable style="width: 110px">
          <el-option label="一般" :value="1" />
          <el-option label="严重" :value="2" />
          <el-option label="紧急" :value="3" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="auth.isInspector" label="整改人">
        <el-select v-model="query.assigneeId" placeholder="全部" clearable filterable style="width: 130px">
          <el-option v-for="u in assignees" :key="u.id" :label="u.realName || u.username" :value="u.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="超期">
        <el-select v-model="query.overdue" placeholder="全部" clearable style="width: 100px">
          <el-option label="是" :value="true" />
          <el-option label="否" :value="false" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <div class="toolbar">
      <span class="count">共 {{ total }} 条</span>
      <el-button v-if="auth.isInspector" type="primary" @click="dialogVisible = true">登记问题</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe @sort-change="onSortChange">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="title" label="主题" min-width="220" sortable="custom">
        <template #default="{ row }">
          <el-link type="primary" @click="goDetail(row.id)">{{ row.title }}</el-link>
        </template>
      </el-table-column>
      <el-table-column prop="severity" label="严重程度" width="100" align="center" sortable="custom">
        <template #default="{ row }">
          <el-tag :type="SEVERITY_MAP[row.severity].type">{{ SEVERITY_MAP[row.severity].label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="95" align="center" sortable="custom">
        <template #default="{ row }">
          <el-tag :type="STATUS_MAP[row.status].type">{{ STATUS_MAP[row.status].label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="超期" width="70" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.overdue" type="danger" effect="dark">超期</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="inspectorName" label="检查人" width="100" sortable="custom" />
      <el-table-column prop="assigneeName" label="整改人" width="100" sortable="custom" />
      <el-table-column prop="deadline" label="整改截止" width="160" sortable="custom">
        <template #default="{ row }">{{ formatTime(row.deadline) }}</template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="160" sortable="custom">
        <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column prop="updateTime" label="更新时间" width="160" sortable="custom">
        <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <IssueActions :issue="row" @action="(verb) => handleAction(verb, row)" />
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

    <IssueFormDialog v-model="dialogVisible" @success="reload" />
    <IssueActionDialog v-model="actionVisible" :verb="actionVerb" :issue="actionIssue" @success="load" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { pageIssues, rectifierOptions } from '../api/issue'
import IssueActionDialog from '../components/IssueActionDialog.vue'
import IssueActions from '../components/IssueActions.vue'
import IssueFormDialog from '../components/IssueFormDialog.vue'
import { useIssueActions } from '../composables/useIssueActions'
import { useAuthStore } from '../stores/auth'
import { SEVERITY_MAP, STATUS_MAP, type IssueListItem, type UserDTO } from '../types'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(false)
const rows = ref<IssueListItem[]>([])
const total = ref(0)
const assignees = ref<UserDTO[]>([])
const dialogVisible = ref(false)
const activeTab = ref('all')

const query = reactive({
  page: 1,
  size: 20,
  status: undefined as number | undefined,
  severity: undefined as number | undefined,
  assigneeId: undefined as number | undefined,
  overdue: undefined as boolean | undefined,
  keyword: '',
  sortField: undefined as string | undefined,
  sortOrder: undefined as 'asc' | 'desc' | undefined,
})

const { handleAction, actionVisible, actionVerb, actionIssue } = useIssueActions(() => load())
const formatTime = (iso?: string) => (iso ? iso.replace('T', ' ').slice(0, 19) : '')

const load = async () => {
  loading.value = true
  try {
    const data = await pageIssues({ ...query, keyword: query.keyword || undefined })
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
  query.severity = undefined
  query.assigneeId = undefined
  query.overdue = undefined
  search()
}

const onTabChange = (name: string | number) => {
  query.status = name === 'all' ? undefined : Number(name)
  search()
}

const onSortChange = ({ prop, order }: { prop: string; order: string | null }) => {
  if (!order) {
    query.sortField = undefined
    query.sortOrder = undefined
  } else {
    query.sortField = prop
    query.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  }
  load()
}

const goDetail = (id: number) => router.push(`/issues/${id}`)
const reload = () => {
  query.page = 1
  load()
}

onMounted(async () => {
  load()
  try {
    assignees.value = await rectifierOptions()
  } catch {
    // 拦截器已提示
  }
})
</script>

<style scoped>
.tabs {
  margin-bottom: 4px;
}
.filter {
  margin-bottom: 4px;
}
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
