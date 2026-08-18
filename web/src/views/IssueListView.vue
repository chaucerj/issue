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
      <el-table-column label="操作" width="230" fixed="right">
        <template #default="{ row }">
          <template v-if="canAccept(row)"><el-button link type="primary" @click="onAccept(row)">接收</el-button></template>
          <template v-if="canSubmit(row)"><el-button link type="primary" @click="onSubmit(row)">提交整改</el-button></template>
          <template v-if="auth.isInspector && row.status === 3">
            <el-button link type="success" @click="onApprove(row)">通过</el-button>
            <el-button link type="warning" @click="onReject(row)">退回</el-button>
          </template>
          <template v-if="auth.isInspector && row.status !== 4">
            <el-button link @click="onDeadline(row)">改时限</el-button>
          </template>
        </template>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  acceptIssue, approveIssue, changeIssueDeadline, pageIssues, rejectIssue, submitIssue,
} from '../api/issue'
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

/** 权限矩阵：接收/提交仅被指派整改人；通过/退回/改时限任意检查人 */
const isMyAssignment = (row: IssueListItem) =>
  !auth.isInspector && auth.user?.id === row.assigneeId
const canAccept = (row: IssueListItem) => row.status === 1 && isMyAssignment(row)
const canSubmit = (row: IssueListItem) => row.status === 2 && isMyAssignment(row)

const confirmBox = (msg: string, title: string) =>
  ElMessageBox.confirm(msg, title, { type: 'warning' }).then(() => true).catch(() => false)

const onAccept = async (row: IssueListItem) => {
  if (!(await confirmBox(`确认接收问题「${row.title}」并开始整改？`, '接收'))) return
  await acceptIssue(row.id)
  ElMessage.success('已接收，状态转为整改中')
  load()
}

const onSubmit = async (row: IssueListItem) => {
  try {
    const { value } = await ElMessageBox.prompt('整改说明（选填，可描述整改措施与结果）', '提交整改', {
      inputType: 'textarea', inputPlaceholder: '如：已更换损坏部件并复测合格',
    })
    await submitIssue(row.id, value || undefined)
    ElMessage.success('已提交，等待检查人验证')
    load()
  } catch {
    // 用户取消
  }
}

const onApprove = async (row: IssueListItem) => {
  if (!(await confirmBox(`验证通过后将关闭问题「${row.title}」，确认？`, '验证通过'))) return
  await approveIssue(row.id)
  ElMessage.success('验证通过，问题已关闭')
  load()
}

const onReject = async (row: IssueListItem) => {
  try {
    const { value } = await ElMessageBox.prompt('退回意见（必填），将退回给整改人继续整改', '退回', {
      inputType: 'textarea',
      inputValidator: (v: string) => (v && v.trim() ? true : '退回意见必填'),
    })
    await rejectIssue(row.id, value.trim())
    ElMessage.success('已退回，问题回到整改中')
    load()
  } catch {
    // 用户取消
  }
}

const onDeadline = async (row: IssueListItem) => {
  try {
    const { value } = await ElMessageBox.prompt('新的整改截止日期（今天或未来）', '修改时限', {
      inputPlaceholder: 'YYYY-MM-DD',
      inputPattern: /^\d{4}-\d{2}-\d{2}$/,
      inputErrorMessage: '请按 YYYY-MM-DD 格式输入',
    })
    await changeIssueDeadline(row.id, value)
    ElMessage.success('时限已修改（不改状态、不更新列表更新时间）')
    load()
  } catch {
    // 用户取消
  }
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
