<template>
  <!-- 操作按钮矩阵：检查人 通过/退回(待验证)/关单(未关闭)/编辑(未关闭，详情页)；被指派整改人 接收/提交 -->
  <span class="actions">
    <el-button v-if="canAccept" link type="primary" @click.stop="emit('action', 'accept')">接收</el-button>
    <el-button v-if="canSubmit" link type="primary" @click.stop="emit('action', 'submit')">提交整改</el-button>
    <el-button v-if="auth.isInspector && issue.status === STATUS.PENDING_REVIEW" link type="success" @click.stop="emit('action', 'approve')">通过</el-button>
    <el-button v-if="auth.isInspector && issue.status === STATUS.PENDING_REVIEW" link type="warning" @click.stop="emit('action', 'reject')">退回</el-button>
    <el-button v-if="auth.isInspector && issue.status !== STATUS.CLOSED" link type="danger" @click.stop="emit('action', 'close')">关单</el-button>
    <el-button v-if="auth.isInspector && issue.status !== STATUS.CLOSED && showEdit" link @click.stop="emit('action', 'edit')">编辑</el-button>
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useAuthStore } from '../stores/auth'
import type { IssueActionVerb } from '../composables/useIssueActions'
import { STATUS, type IssueDetail, type IssueListItem } from '../types'

const props = defineProps<{ issue: IssueListItem | IssueDetail; showEdit?: boolean }>()
const emit = defineEmits<{ action: [verb: IssueActionVerb] }>()

const auth = useAuthStore()
const isMyAssignment = computed(() => !auth.isInspector && auth.user?.id === props.issue.assigneeId)
const canAccept = computed(() => props.issue.status === STATUS.PENDING && isMyAssignment.value)
const canSubmit = computed(() => props.issue.status === STATUS.RECTIFYING && isMyAssignment.value)
</script>
