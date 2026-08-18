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
