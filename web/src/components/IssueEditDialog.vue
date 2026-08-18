<template>
  <el-dialog :model-value="modelValue" title="编辑问题详情" width="540px" @update:model-value="emit('update:modelValue', $event)">
    <el-alert type="info" :closable="false" show-icon title="主题与整改责任人不可修改；仅可调整描述、严重程度与整改时限" class="tip" />
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="描述" prop="description">
        <el-input v-model="form.description" type="textarea" :rows="4" />
      </el-form-item>
      <el-form-item label="严重程度" prop="severity">
        <el-radio-group v-model="form.severity">
          <el-radio :value="1">一般</el-radio>
          <el-radio :value="2">严重</el-radio>
          <el-radio :value="3">紧急</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="整改时限" prop="deadline">
        <el-date-picker v-model="form.deadline" type="datetime" value-format="YYYY-MM-DD HH:mm:ss"
                        :disabled-date="disablePast" :default-time="defaultTime" style="width: 100%" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { editIssue } from '../api/issue'
import type { IssueDetail } from '../types'

const props = defineProps<{ modelValue: boolean; issue: IssueDetail | null }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean]; success: [] }>()

const formRef = ref<FormInstance>()
const saving = ref(false)
const form = reactive({ description: '', severity: 1, deadline: '' })

watch(() => props.modelValue, (open) => {
  if (open && props.issue) {
    form.description = props.issue.description
    form.severity = props.issue.severity
    form.deadline = props.issue.deadline
  }
})

const disablePast = (d: Date) => d.getTime() < Date.now() - 24 * 60 * 60 * 1000
const defaultTime = new Date(2000, 0, 1, 18, 0, 0)

const rules: FormRules = {
  description: [{ required: true, message: '请输入描述', trigger: 'blur' }],
  severity: [{ required: true, message: '请选择严重程度', trigger: 'change' }],
  deadline: [{ required: true, message: '请选择整改截止日期', trigger: 'change' }],
}

const save = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    await editIssue(props.issue!.id, { ...form })
    ElMessage.success('已保存（不改状态与列表更新时间）')
    emit('update:modelValue', false)
    emit('success')
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.tip {
  margin-bottom: 16px;
}
</style>
