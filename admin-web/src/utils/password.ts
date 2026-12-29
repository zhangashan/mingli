/** 密码策略：至少 8 位，且同时包含字母与数字，最长 64 位，UTF-8 编码不超过 72 字节（对齐后端 bcrypt 上限）。 */
export const PASSWORD_HINT = '至少 8 位，且同时包含字母和数字'
export const PASSWORD_RULE_MESSAGE = '密码需至少 8 位，且同时包含字母和数字'
export const PASSWORD_MAX_BYTES = 72

export function passwordByteLength(pwd: string): number {
  return new TextEncoder().encode(pwd).length
}

export function isStrongPassword(pwd: string): boolean {
  return pwd.length >= 8 && pwd.length <= 64 && passwordByteLength(pwd) <= PASSWORD_MAX_BYTES && /[A-Za-z]/.test(pwd) && /\d/.test(pwd)
}

/** 返回错误提示；通过校验时返回空字符串。 */
export function validatePassword(pwd: string, label = '密码'): string {
  if (pwd.length > 64) return `${label}不能超过 64 位`
  if (passwordByteLength(pwd) > PASSWORD_MAX_BYTES) return `${label}长度不能超过 72 字节`
  if (!isStrongPassword(pwd)) return label === '密码' ? PASSWORD_RULE_MESSAGE : `${label}需至少 8 位，且同时包含字母和数字`
  return ''
}
