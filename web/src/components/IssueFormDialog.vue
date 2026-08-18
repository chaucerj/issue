<template>
  <el-dialog :model-value="modelValue" title="登记问题" width="560px" @update:model-value="emit('update:modelValue', $event)" @open="loadAssignees" @closed="reset">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="主题" prop="title">
        <el-input v-model="form.title" maxlength="200" show-word-limit placeholder="问题主题" />
      </el-form-item>
      <el-form-item label="描述" prop="description">
        <el-input v-model="form.description" type="textarea" :rows="4" placeholder="问题详细描述" />
      </el-form-item>
      <el-form-item label="严重程度" prop="severity">
        <el-radio-group v-model="form.severity">
          <el-radio v-for="(opt, code) in SEVERITY_MAP" :key="code" :value="Number(code)">{{ opt.label }}</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="整改责任人" prop="assigneeId">
        <el-select v-model="form.assigneeId" placeholder="选择整改人" style="width: 100%">
          <el-option v-for="u in assignees" :key="u.id" :label="u.realName || u.username" :value="u.id" />
        </el-select>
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
      <el-form-item label="整改时限" prop="deadline">
        <el-date-picker v-model="form.deadline" type="datetime" value-format="YYYY-MM-DD HH:mm:ss"
                        placeholder="整改截止时间（精确到秒）" :disabled-date="disablePast"
                        :default-time="defaultTime" style="width: 100%" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">提交登记</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules, type UploadFile, type UploadUserFile } from 'element-plus'
import { createIssue } from '../api/issue'
import { rectifierOptions } from '../api/user'
import { SEVERITY_MAP, type UserDTO } from '../types'
import { UPLOAD_ACCEPT, validateUploadFile } from '../utils/upload'

const props = defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean]; success: [] }>()

const formRef = ref<FormInstance>()
const saving = ref(false)
const assignees = ref<UserDTO[]>([])
const form = reactive({ title: '', description: '', severity: 1, assigneeId: undefined as number | undefined, deadline: '' })
const fileList = ref<UploadUserFile[]>([])

const disablePast = (d: Date) => d.getTime() < Date.now() - 24 * 60 * 60 * 1000 // 日期级禁过去天；当天内过去时刻由后端校验
const defaultTime = new Date(2000, 0, 1, 18, 0, 0) // 默认 18:00:00

const rules: FormRules = {
  title: [
    { required: true, message: '请输入主题', trigger: 'blur' },
    { max: 200, message: '主题最长 200 字', trigger: 'blur' },
  ],
  description: [{ required: true, message: '请输入描述', trigger: 'blur' }],
  severity: [{ required: true, message: '请选择严重程度', trigger: 'change' }],
  assigneeId: [{ required: true, message: '请选择整改责任人', trigger: 'change' }],
  deadline: [{ required: true, message: '请选择整改截止日期', trigger: 'change' }],
}

const loadAssignees = async () => {
  try {
    assignees.value = await rectifierOptions()
  } catch {
    // 拦截器已提示
  }
}

const reset = () => {
  formRef.value?.resetFields()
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

watch(() => props.modelValue, (open) => {
  if (open) fileList.value = []
})

const save = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    const files = fileList.value.map(f => f.raw).filter(f => !!f) as File[]
    await createIssue({ ...form, assigneeId: form.assigneeId!, files })
    ElMessage.success('登记成功，已生成整改单')
    emit('update:modelValue', false)
    emit('success')
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}
</script>
