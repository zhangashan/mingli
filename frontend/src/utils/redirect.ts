/**
 * 登录后的站内回跳地址校验：只接受以单个 "/" 开头的站内路径。
 * 拒绝 "//host"、"/\\host" 这类协议相对地址，以及含反斜杠或控制字符的值，防止开放重定向。
 */
export function safeRedirect(redirect: unknown, fallback = '/'): string {
  if (typeof redirect !== 'string') return fallback
  const value = redirect.trim()
  if (!value.startsWith('/')) return fallback
  if (value.startsWith('//') || value.startsWith('/\\')) return fallback
  if (value.includes('\\') || /[\u0000-\u001f\u007f]/.test(value)) return fallback
  return value
}
