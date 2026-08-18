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

export const ROLE_MAP: Record<number, string> = { 1: '检查人', 2: '整改人' }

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
  updateTime: string
}

export type TagType = 'info' | 'primary' | 'warning' | 'success' | 'danger'

export const STATUS_MAP: Record<number, { label: string; type: TagType }> = {
  1: { label: '待整改', type: 'info' },
  2: { label: '整改中', type: 'primary' },
  3: { label: '待验证', type: 'warning' },
  4: { label: '已关闭', type: 'success' },
}

export const SEVERITY_MAP: Record<number, { label: string; type: TagType }> = {
  1: { label: '一般', type: 'info' },
  2: { label: '严重', type: 'warning' },
  3: { label: '紧急', type: 'danger' },
}
