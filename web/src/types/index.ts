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
