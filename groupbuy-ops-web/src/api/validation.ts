const USERNAME_PATTERN = /^[a-z0-9][a-z0-9._-]{2,63}$/i
const CONTROL_CHARACTER = /[\u0000-\u001f\u007f-\u009f]/u

export function validateUsername(value: string): string | null {
  return USERNAME_PATTERN.test(value.trim())
    ? null
    : '登录名须为 3 至 64 位，以字母或数字开头，可包含点、短横线和下划线'
}

export function validateDisplayName(value: string): string | null {
  const length = value.trim().length
  return length >= 1 && length <= 64 && !CONTROL_CHARACTER.test(value)
    ? null
    : '显示名称须为 1 至 64 个字符，且不能包含控制字符'
}

export function validatePassword(value: string): string | null {
  return value.trim() && Array.from(value).length >= 12
    && new TextEncoder().encode(value).length <= 72 && !CONTROL_CHARACTER.test(value)
    ? null
    : '密码至少 12 个字符，UTF-8 编码不超过 72 字节，且不能包含控制字符'
}
