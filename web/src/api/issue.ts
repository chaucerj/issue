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
