<template>
  <el-dialog :model-value="modelValue" :title="config.title" width="480px" @update:model-value="emit('update:modelValue', $event)" @closed="reset">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="70px">
      <el-form-item :label="config.commentLabel" prop="comment">
        <el-input v-model="form.comment" type="textarea" :rows="3" :placeholder="config.placeholder" />
      </el-form-item>
      <el-form-item label="附件">
        <el-upload v-model:file-list="fileList" :auto-upload="false" multiple :limit="5" :accept="UPLOAD_ACCEPT"
                   :on-change="onFileAdd"
                   :on-exceed="() => ElMessage.warning('单次最多 5 个附件')">
          <el-button>选择文件</el-button>
          <template #tip>
            <div class="el-upload__tip">图片 / pdf / word / excel / txt，单个 ≤10MB，选填</div>
          </template>
        </el-upload>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">{{ config.confirmText }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules, type UploadFile, type UploadUserFile } from 'element-plus'
import { acceptIssue, approveIssue, closeIssue, rejectIssue, submitIssue, type ActionPayload } from '../api/issue'
import type { ActionDialogVerb } from '../composables/useIssueActions'
import type { IssueListItem } from '../types'
import { UPLOAD_ACCEPT, validateUploadFile } from '../utils/upload'

const props = defineProps<{ modelValue: boolean; verb: ActionDialogVerb; issue: IssueListItem | null }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean]; success: [] }>()

interface ActionConfig {
  title: string
  commentLabel: string
  placeholder: string
  confirmText: string
  commentRequired: boolean
  call: (id: number, p: ActionPayload) => Promise<unknown>
}

const CONFIG: Record<ActionDialogVerb, ActionConfig> = {
  accept: { title: '接收', commentLabel: '说明', placeholder: '选填，如：已收到，安排本周处理', confirmText: '确认接收', commentRequired: false, call: acceptIssue },
  submit: { title: '提交整改', commentLabel: '整改说明', placeholder: '整改措施与结果，可附佐证图片', confirmText: '提交', commentRequired: false, call: submitIssue },
  approve: { title: '验证通过', commentLabel: '验证说明', placeholder: '选填，如：现场复核合格', confirmText: '通过并关闭', commentRequired: false, call: approveIssue },
  reject: { title: '退回', commentLabel: '退回意见', placeholder: '必填：说明不符合项，退回整改人继续整改', confirmText: '退回', commentRequired: true, call: rejectIssue },
  close: { title: '直接关单', commentLabel: '关单理由', placeholder: '选填，如：重复登记 / 线下已处理', confirmText: '关单', commentRequired: false, call: closeIssue },
}

const config = computed<ActionConfig>(() => {
  const c = CONFIG[props.verb]
  if (!c) {
    // 显式失败：未知 verb 不再静默按「接收」处理
    console.error(`未知操作类型: ${props.verb}`)
    throw new Error(`未知操作类型: ${props.verb}`)
  }
  return c
})

const formRef = ref<FormInstance>()
const saving = ref(false)
const fileList = ref<UploadUserFile[]>([])
const form = reactive({ comment: '' })

const rules = computed<FormRules>(() => ({
  comment: config.value.commentRequired
    ? [{ required: true, message: '退回意见必填', trigger: 'blur' }]
    : [],
}))

watch(() => props.modelValue, (open) => {
  if (open) {
    form.comment = ''
    fileList.value = []
  }
})

const reset = () => {
  formRef.value?.resetFields()
  fileList.value = []
}

/** 客户端预检（与后端 30008 规则一致；auto-upload=false 下 before-upload 不触发，须在 on-change 拦截） */
const onFileAdd = (file: UploadFile, files: UploadUserFile[]) => {
  if (file.status !== 'ready' || !file.raw) return
  const error = validateUploadFile(file.raw)
  if (error) {
    ElMessage.error(error)
    fileList.value = files.filter(f => f.uid !== file.uid)
  }
}

const save = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    const files = fileList.value.map(f => f.raw).filter(f => !!f) as File[]
    await config.value.call(props.issue!.id, { comment: form.comment || undefined, files })
    ElMessage.success(config.value.title + '成功')
    emit('update:modelValue', false)
    emit('success')
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}
</script>
