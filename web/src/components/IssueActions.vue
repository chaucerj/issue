<template>
  <!-- 操作按钮矩阵：检查人 通过/退回(待验证)/关单(未关闭)/编辑(未关闭，详情页)；被指派整改人 接收/提交 -->
  <span class="actions">
    <el-button v-if="canAccept" link type="primary" @click.stop="emit('action', 'accept')">接收</el-button>
    <el-button v-if="canSubmit" link type="primary" @click.stop="emit('action', 'submit')">提交整改</el-button>
    <el-button v-if="auth.isInspector && issue.status === STATUS_PENDING_REVIEW" link type="success" @click.stop="emit('action', 'approve')">通过</el-button>
    <el-button v-if="auth.isInspector && issue.status === STATUS_PENDING_REVIEW" link type="warning" @click.stop="emit('action', 'reject')">退回</el-button>
    <el-button v-if="auth.isInspector && issue.status !== STATUS_CLOSED" link type="danger" @click.stop="emit('action', 'close')">关单</el-button>
    <el-button v-if="auth.isInspector && issue.status !== STATUS_CLOSED && showEdit" link @click.stop="emit('action', 'edit')">编辑</el-button>
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useAuthStore } from '../stores/auth'
import type { IssueActionVerb } from '../composables/useIssueActions'
import type { IssueDetail, IssueListItem } from '../types'

/** 问题状态码（与后端 IssueStatus 枚举、types STATUS_MAP 对齐） */
const STATUS_PENDING = 1 // 待整改（待接收）
const STATUS_RECTIFYING = 2 // 整改中
const STATUS_PENDING_REVIEW = 3 // 待验证
const STATUS_CLOSED = 4 // 已关闭

const props = defineProps<{ issue: IssueListItem | IssueDetail; showEdit?: boolean }>()
const emit = defineEmits<{ action: [verb: IssueActionVerb] }>()

const auth = useAuthStore()
const isMyAssignment = computed(() => !auth.isInspector && auth.user?.id === props.issue.assigneeId)
const canAccept = computed(() => props.issue.status === STATUS_PENDING && isMyAssignment.value)
const canSubmit = computed(() => props.issue.status === STATUS_RECTIFYING && isMyAssignment.value)
</script>
