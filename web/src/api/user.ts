import http from './http'
import type { PageResult, UserDTO } from '../types'

export interface UserPageQuery {
  page: number
  size: number
  keyword?: string
  role?: number
}

export const pageUsers = (params: UserPageQuery) =>
  http.get<never, PageResult<UserDTO>>('/users', { params })

export const createUser = (data: { username: string; password: string; realName?: string; role: number }) =>
  http.post<never, UserDTO>('/users', data)

export const updateUser = (id: number, data: { realName?: string; role: number }) =>
  http.put<never, UserDTO>(`/users/${id}`, data)

export const deleteUser = (id: number) => http.delete<never, void>(`/users/${id}`)

export const resetPassword = (id: number) => http.put<never, void>(`/users/${id}/reset-password`)

/** 整改人下拉候选（登记/筛选用） */
export const rectifierOptions = () => http.get<never, UserDTO[]>('/users/options', { params: { role: 2 } })
