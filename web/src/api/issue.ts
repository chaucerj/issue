import http from './http'
import type { IssueDetail, IssueListItem, PageResult, UserDTO } from '../types'

export interface CreateIssuePayload {
  title: string
  description: string
  severity: number
  assigneeId: number
  deadline: string
  files?: File[]
}

export interface IssuePageQuery {
  page: number
  size: number
  status?: number
  severity?: number
  assigneeId?: number
  overdue?: boolean
  keyword?: string
  sortField?: string
  sortOrder?: 'asc' | 'desc'
}

export const createIssue = (data: CreateIssuePayload) => {
  const form = new FormData()
  Object.entries(data).forEach(([k, v]) => {
    if (k === 'files') return
    if (v !== undefined && v !== null) form.append(k, String(v))
  })
  ;(data.files || []).forEach(f => form.append('files', f))
  return http.post<never, IssueListItem>('/issues', form)
}

export const pageIssues = (params: IssuePageQuery) =>
  http.get<never, PageResult<IssueListItem>>('/issues', { params })

export const getIssue = (id: number) => http.get<never, IssueDetail>(`/issues/${id}`)

export interface EditIssuePayload {
  description: string
  severity: number
  deadline: string
}

export const editIssue = (id: number, data: EditIssuePayload) =>
  http.put<never, IssueListItem>(`/issues/${id}`, data)

export const rectifierOptions = () => http.get<never, UserDTO[]>('/users/options', { params: { role: 2 } })

export interface ActionPayload {
  comment?: string
  files?: File[]
}

/** 状态机动作（multipart）：comment 可选（退回由后端强制必填），可附佐证文件 */
const act = (id: number, verb: string, payload?: ActionPayload) => {
  const form = new FormData()
  if (payload?.comment) form.append('comment', payload.comment)
  ;(payload?.files || []).forEach(f => form.append('files', f))
  return http.post<never, IssueListItem>(`/issues/${id}/${verb}`, form)
}

export const acceptIssue = (id: number, p?: ActionPayload) => act(id, 'accept', p)
export const submitIssue = (id: number, p?: ActionPayload) => act(id, 'submit', p)
export const approveIssue = (id: number, p?: ActionPayload) => act(id, 'approve', p)
export const rejectIssue = (id: number, p: ActionPayload) => act(id, 'reject', p)
export const closeIssue = (id: number, p?: ActionPayload) => act(id, 'close', p)

/** 附件二进制（带 Authorization 头获取，避免 token 进 URL） */
export const fetchAttachmentBlob = (attachmentId: number) =>
  http.get<never, Blob>(`/attachments/${attachmentId}`, { responseType: 'blob' })
