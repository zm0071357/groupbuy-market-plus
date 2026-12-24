import { OpsApiError, type DccKey } from '../../api/ops'

export function mallIdError(value: string) {
  return /^[a-z0-9][a-z0-9_-]{0,31}$/.test(value.trim())
    ? '' : '商城标识须以小写字母或数字开头，可包含下划线和短横线，最多 32 个字符。'
}

export function mallNameError(value: string) {
  if (!value.trim()) return '请输入商城名称。'
  return value.trim().length > 100 || /[\p{Cc}]/u.test(value)
    ? '商城名称最多 100 个字符，请移除控制字符。' : ''
}

export function callbackError(value: string) {
  const text = value.trim()
  try {
    const url = new URL(text)
    if (/^https:\/\//i.test(text) && url.hostname && !url.username && !url.password
      && url.port !== '0' && !/[?#\s\\]/u.test(text) && !/^https:\/\/[^/]*@/i.test(text)
      && text.length <= 2048) return ''
  } catch {
    // 统一提示缺少协议、主机或其他 URL 格式错误。
  }
  return '请输入有效的 HTTPS 回调地址，最多 2048 个字符，且不含用户信息、查询参数或片段。'
}

export function dccValue(key: DccKey, value: string): string {
  const trimmed = value.trim()
  if (key === 'downgradeSwitch' && !['0', '1'].includes(trimmed)) {
    throw new Error('请选择开启或关闭试算降级。')
  }
  if (key === 'cutRange') {
    if (!/^[0-9]{1,3}$/.test(trimmed) || Number(trimmed) > 100) {
      throw new Error('请输入 0 至 100 的整数。')
    }
    return String(Number(trimmed))
  }
  if (key === 'paymentReportWindowSeconds') {
    const seconds = Number(trimmed)
    if (!/^[0-9]{1,4}$/.test(trimmed) || seconds < 1 || seconds > 3600) {
      throw new Error('请输入 1 至 3600 的整数秒数。')
    }
    return String(seconds)
  }
  if (key === 'scBlack' && trimmed) {
    if (trimmed.length > 1024) throw new Error('名单最多 1024 个字符。')
    const codes = trimmed.split(',').map(code => code.trim())
    if (codes.some(code => !/^[a-zA-Z0-9_-]{1,32}$/.test(code))) {
      throw new Error('请用英文逗号分隔来源或渠道编码，每项最多 32 个字符。')
    }
    return [...new Set(codes)].join(',')
  }
  return trimmed
}

export function isUncertainWrite(error: unknown) {
  return !(error instanceof OpsApiError) || error.status === 0 || error.status >= 500 || error.code === 'INVALID_RESPONSE'
}
