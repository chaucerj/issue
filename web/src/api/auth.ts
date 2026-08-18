import http from './http'
import type { UserDTO } from '../types'

export interface LoginResp {
  token: string
  user: UserDTO
}

export const login = (username: string, password: string) =>
  http.post<never, LoginResp>('/auth/login', { username, password })

export const logout = () => http.post<never, void>('/auth/logout')

export const changePassword = (data: { oldPassword: string; newPassword: string }) =>
  http.put<never, void>('/auth/password', data)

export const me = () => http.get<never, UserDTO>('/auth/me')

export const updateProfile = (data: { username: string; realName?: string }) =>
  http.put<never, UserDTO>('/auth/profile', data)
