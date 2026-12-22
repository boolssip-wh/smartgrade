export const EMAIL_PATTERN = /^[A-Za-z0-9._%+-]+@qq\.com$/i
export const EMAIL_HINT = '请使用 QQ 邮箱绑定，例如 123456@qq.com'

export function isValidEmail(value) {
  return EMAIL_PATTERN.test(String(value || '').trim())
}
