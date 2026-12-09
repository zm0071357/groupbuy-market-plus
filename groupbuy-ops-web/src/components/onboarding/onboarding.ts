import type { ApplicationInput, ApplicationState, MallApplication } from '../../api/merchant'

const labels: Record<ApplicationState, string> = {
  PENDING_REVIEW: '待审核',
  REJECTED: '已驳回',
  PENDING_OPEN: '待开通',
  OPENED: '已开通',
}

const dateTime = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
})

export function applicationStatus(application: Pick<MallApplication, 'status' | 'openingPending'>) {
  return application.openingPending ? '开通结果待确认' : labels[application.status]
}

export function formatApplicationTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.valueOf()) ? '—' : dateTime.format(date)
}

export function validateCallback(value: string) {
  try {
    const url = new URL(value)
    if (value.length <= 2048 && /^https:\/\//i.test(value) && url.protocol === 'https:' && url.hostname
      && !url.username && !url.password && !/[?#\\\s]/.test(value)) return ''
  } catch {
    // 地址解析失败时给出一致的字段提示。
  }
  return '请输入有效的 HTTPS 地址，且地址中不得包含账号、密码、查询参数或片段。'
}

export function emptyApplication(): ApplicationInput {
  return { name: '', contactName: '', contactInfo: '', callbackUrl: '' }
}

interface PendingSubmission {
  id: string
  input: ApplicationInput
  conflict?: boolean
}

const pendingSubmissions = new Map<number, PendingSubmission>()

function submissionStorageKey(accountId: number) {
  return `groupbuy-merchant.submission.${accountId}`
}

export function pendingSubmission(accountId: number) {
  const inMemory = pendingSubmissions.get(accountId)
  if (inMemory) return inMemory
  try {
    const stored = sessionStorage.getItem(submissionStorageKey(accountId))
    return stored ? JSON.parse(stored) as PendingSubmission : null
  } catch {
    return null
  }
}

function saveSubmission(accountId: number, pending: PendingSubmission) {
  pendingSubmissions.set(accountId, pending)
  try {
    sessionStorage.setItem(submissionStorageKey(accountId), JSON.stringify(pending))
  } catch {
    // 浏览器存储不可用时，当前页面仍然可以重试。
  }
}

function generateSubmissionId() {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-')
}

export function submissionId(accountId: number, input: ApplicationInput) {
  const existing = pendingSubmission(accountId)
  if (existing) return existing.id
  const id = generateSubmissionId()
  saveSubmission(accountId, { id, input: { ...input } })
  return id
}

export function markSubmissionConflict(accountId: number) {
  const pending = pendingSubmission(accountId)
  if (pending) saveSubmission(accountId, { ...pending, conflict: true })
}

export function forgetSubmission(accountId: number) {
  pendingSubmissions.delete(accountId)
  try {
    sessionStorage.removeItem(submissionStorageKey(accountId))
  } catch {
    // 浏览器存储不可用时，内存记录已清除。
  }
}
