<template>
  <div v-if="detail" class="detail">
    <div class="head">
      <el-page-header @back="router.back()">
        <template #content>
          <span class="title">{{ detail.title }}</span>
          <el-tag :type="STATUS_MAP[detail.status].type" class="ml">{{ STATUS_MAP[detail.status].label }}</el-tag>
          <el-tag v-if="detail.overdue" type="danger" effect="dark" class="ml">超期</el-tag>
        </template>
        <template #extra>
          <IssueActions :issue="detail" show-edit @action="(verb) => handleAction(verb, detail!)" />
        </template>
      </el-page-header>
    </div>

    <el-row :gutter="16">
      <el-col :span="14">
        <el-card header="基本信息">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="ID">{{ detail.id }}</el-descriptions-item>
            <el-descriptions-item label="严重程度">
              <el-tag :type="SEVERITY_MAP[detail.severity].type">{{ SEVERITY_MAP[detail.severity].label }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="检查人">{{ detail.inspectorName }}</el-descriptions-item>
            <el-descriptions-item label="整改人">{{ detail.assigneeName }}</el-descriptions-item>
            <el-descriptions-item label="整改截止">{{ formatTime(detail.deadline) }}</el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ formatTime(detail.createTime) }}</el-descriptions-item>
            <el-descriptions-item label="更新时间（最近状态变化）" :span="2">{{ formatTime(detail.updateTime) }}</el-descriptions-item>
            <el-descriptions-item label="描述" :span="2">
              <div class="desc">{{ detail.description }}</div>
            </el-descriptions-item>
            <el-descriptions-item label="登记附件" :span="2">
              <AttachmentList v-if="detail.attachments?.length" :attachments="detail.attachments" />
              <span v-else class="empty">无</span>
            </el-descriptions-item>
          </el-descriptions>
        </el-card>

        <el-card header="整改结果" class="result-card">
          <template v-if="latestSubmit">
            <div class="result-head">
              <el-tag type="warning" size="small">提交整改</el-tag>
              <span class="operator">{{ latestSubmit.operatorName }}</span>
              <span class="time">{{ formatTime(latestSubmit.createTime) }}</span>
            </div>
            <div class="result-comment">{{ latestSubmit.comment || '（未填写说明）' }}</div>
            <AttachmentList v-if="latestSubmit.attachments?.length" :attachments="latestSubmit.attachments" />
          </template>
          <el-empty v-else description="暂未提交整改结果" :image-size="60" />
        </el-card>
      </el-col>
      <el-col :span="10">
        <el-card header="处理日志（倒序）">
          <el-timeline>
            <el-timeline-item v-for="log in detail.logs" :key="log.id" :timestamp="formatTime(log.createTime)" placement="top">
              <div class="log-line">
                <el-tag :type="ACTION_MAP[log.action]?.type ?? 'info'" size="small">{{ ACTION_MAP[log.action]?.label ?? log.action }}</el-tag>
                <span class="operator">{{ log.operatorName }}</span>
                <span v-if="log.fromStatus !== null && log.toStatus !== null" class="transition">
                  {{ STATUS_MAP[log.fromStatus!]?.label }} → {{ STATUS_MAP[log.toStatus!]?.label }}
                </span>
              </div>
              <div v-if="log.comment" class="comment">{{ log.comment }}</div>
            </el-timeline-item>
          </el-timeline>
        </el-card>
      </el-col>
    </el-row>

    <IssueEditDialog v-model="editVisible" :issue="detail" @success="load" />
    <IssueActionDialog v-model="actionVisible" :verb="actionVerb" :issue="actionIssue" @success="load" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getIssue } from '../api/issue'
import IssueActionDialog from '../components/IssueActionDialog.vue'
import IssueActions from '../components/IssueActions.vue'
import AttachmentList from '../components/AttachmentList.vue'
import IssueEditDialog from '../components/IssueEditDialog.vue'
import { useIssueActions } from '../composables/useIssueActions'
import { computed } from 'vue'
import { ACTION_MAP, SEVERITY_MAP, STATUS_MAP, type IssueDetail } from '../types'

const route = useRoute()
const router = useRouter()
const detail = ref<IssueDetail | null>(null)
const { editVisible, handleAction, actionVisible, actionVerb, actionIssue } = useIssueActions(() => load())

const formatTime = (iso?: string) => (iso ? iso.replace('T', ' ').slice(0, 19) : '')

/** 整改结果 = 最近一次「提交整改」（含退回后重新提交），独立区块展示 */
const latestSubmit = computed(() =>
  detail.value?.logs.find(l => l.action === 3) ?? null)

const load = async () => {
  try {
    detail.value = await getIssue(Number(route.params.id))
  } catch {
    // 拦截器已提示
  }
}

onMounted(load)
</script>

<style scoped>
.head {
  margin-bottom: 16px;
}
.title {
  font-size: 16px;
  font-weight: 600;
  margin-right: 8px;
}
.ml {
  margin-left: 6px;
}
.desc {
  white-space: pre-wrap;
}
.log-line {
  display: flex;
  align-items: center;
  gap: 8px;
}
.operator {
  font-weight: 600;
}
.transition {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.comment {
  margin-top: 4px;
  color: var(--el-text-color-regular);
  font-size: 13px;
}
.result-card {
  margin-top: 16px;
}
.result-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.result-head .time {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.result-comment {
  white-space: pre-wrap;
  margin-bottom: 8px;
}
.empty {
  color: var(--el-text-color-secondary);
}
</style>
