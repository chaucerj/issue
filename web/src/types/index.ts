export interface UserDTO {
  id: number
  username: string
  realName: string | null
  /** 1=检查人 2=整改人 */
  role: number
  createTime?: string
}

export interface PageResult<T> {
  records: T[]
  total: number
  current: number
  size: number
}

export const ROLE_MAP: Record<number, { label: string; type: TagType }> = {
  1: { label: '检查人', type: 'danger' },
  2: { label: '整改人', type: 'primary' },
}

export interface IssueListItem {
  id: number
  title: string
  severity: number
  status: number
  inspectorId: number
  inspectorName: string
  assigneeId: number
  assigneeName: string
  deadline: string
  overdue: boolean
  createTime: string
  modifyTime: string
}

export interface IssueLogItem {
  id: number
  operatorId: number
  operatorName: string
  action: number
  fromStatus: number | null
  toStatus: number | null
  comment: string | null
  createTime: string
  attachments: AttachmentItem[]
}

export interface AttachmentItem {
  id: number
  logId: number
  originalName: string
  fileSize: number
  contentType: string | null
  uploaderId: number
  createTime: string
}

export interface IssueDetail extends IssueListItem {
  description: string
  logs: IssueLogItem[]
  attachments: AttachmentItem[]
}

export type TagType = 'info' | 'primary' | 'warning' | 'success' | 'danger'

/** 问题状态码（与后端 IssueStatus 枚举对齐；状态取值单一真相，STATUS_MAP 与组件均从这里取） */
export const STATUS = { PENDING: 1, RECTIFYING: 2, PENDING_REVIEW: 3, CLOSED: 4 } as const

export const STATUS_MAP: Record<number, { label: string; type: TagType }> = {
  [STATUS.PENDING]: { label: '待整改', type: 'info' },
  [STATUS.RECTIFYING]: { label: '整改中', type: 'primary' },
  [STATUS.PENDING_REVIEW]: { label: '待验证', type: 'warning' },
  [STATUS.CLOSED]: { label: '已关闭', type: 'success' },
}

export const SEVERITY_MAP: Record<number, { label: string; type: TagType }> = {
  1: { label: '一般', type: 'info' },
  2: { label: '严重', type: 'warning' },
  3: { label: '紧急', type: 'danger' },
}

export const ACTION_MAP: Record<number, { label: string; type: TagType }> = {
  1: { label: '登记', type: 'info' },
  2: { label: '接收', type: 'primary' },
  3: { label: '提交整改', type: 'warning' },
  4: { label: '验证通过', type: 'success' },
  5: { label: '退回', type: 'danger' },
  6: { label: '修改时限', type: 'info' },
  7: { label: '编辑', type: 'info' },
  8: { label: '关单', type: 'success' },
}
