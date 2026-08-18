import http from './http'
import type { IssueListItem, PageResult, UserDTO } from '../types'

export interface CreateIssuePayload {
  title: string
  description: string
  severity: number
  assigneeId: number
  deadline: string
}

export const createIssue = (data: CreateIssuePayload) =>
  http.post<never, IssueListItem>('/issues', data)

export const pageIssues = (params: { page: number; size: number }) =>
  http.get<never, PageResult<IssueListItem>>('/issues', { params })

export const rectifierOptions = () => http.get<never, UserDTO[]>('/users/options', { params: { role: 2 } })

/** 状态机动作：comment 可选（退回由后端强制必填） */
const act = (id: number, verb: string, comment?: string) =>
  http.post<never, IssueListItem>(`/issues/${id}/${verb}`, { comment: comment || undefined })

export const acceptIssue = (id: number, comment?: string) => act(id, 'accept', comment)
export const submitIssue = (id: number, comment?: string) => act(id, 'submit', comment)
export const approveIssue = (id: number, comment?: string) => act(id, 'approve', comment)
export const rejectIssue = (id: number, comment: string) => act(id, 'reject', comment)

export const changeIssueDeadline = (id: number, deadline: string) =>
  http.post<never, IssueListItem>(`/issues/${id}/deadline`, { deadline })
