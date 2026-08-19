import { ElMessage, type UploadFile, type UploadUserFile } from 'element-plus'
import type { Ref } from 'vue'

/** 上传客户端预检规则，与后端 AttachmentServiceImpl 白名单/大小限制保持一致（后端仍为权威，错误码 30008） */
const ALLOWED_EXTENSIONS = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp', 'pdf', 'doc', 'docx', 'xls', 'xlsx', 'txt']
const MAX_SIZE_BYTES = 10 * 1024 * 1024

/** el-upload accept 属性（类型白名单） */
export const UPLOAD_ACCEPT = ALLOWED_EXTENSIONS.map(e => '.' + e).join(',')

/** 校验单个文件，通过返回 null，否则返回错误提示文案 */
export const validateUploadFile = (file: File): string | null => {
  const name = file.name
  const ext = name.slice(name.lastIndexOf('.') + 1).toLowerCase()
  if (!ALLOWED_EXTENSIONS.includes(ext)) {
    return `「${name}」类型不允许（仅支持图片/pdf/word/excel/txt）`
  }
  if (file.size > MAX_SIZE_BYTES) {
    return `「${name}」超过 10MB 限制`
  }
  return null
}

/** el-upload on-change 拦截：客户端预检，不合格文件提示并移除（auto-upload=false 下 before-upload 不触发） */
export const makeOnFileAdd = (fileList: Ref<UploadUserFile[]>) => (file: UploadFile, files: UploadUserFile[]) => {
  if (file.status !== 'ready' || !file.raw) return
  const error = validateUploadFile(file.raw)
  if (error) {
    ElMessage.error(error)
    fileList.value = files.filter(f => f.uid !== file.uid)
  }
}
