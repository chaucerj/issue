/** ISO 时间字符串 → 'yyyy-MM-dd HH:mm:ss'（截到秒）；空值返回空串 */
export const formatTime = (iso?: string) => (iso ? iso.replace('T', ' ').slice(0, 19) : '')
