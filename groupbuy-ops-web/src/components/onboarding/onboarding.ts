import type { ApplicationInput, ApplicationState, MallApplication } from '../../api/merchant'

const labels: Record<ApplicationState, string> = {
  PENDING_REVIEW: '待审核',
  REJECTED: '已驳回',
  PENDING_ACTIVATION: '登记待确认',
  ACTIVE: '已接入',
}

const dateTime = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
})

export function applicationStatus(application: Pick<MallApplication, 'status'>) {
  return labels[application.status]
}

export function formatApplicationTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.valueOf()) ? '—' : dateTime.format(date)
}

export function emptyApplication(): ApplicationInput {
  return { name: '', legalEntity: '', website: '', contactName: '', contactInfo: '' }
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
    if (!stored) return null
    const previous = JSON.parse(stored) as PendingSubmission
    if (typeof previous.input?.legalEntity !== 'string' || typeof previous.input?.website !== 'string') {
      // 旧版待确认请求字段已变化，引导用户先核对已存在的记录。
      return { id: previous.id, input: emptyApplication(), conflict: true }
    }
    return previous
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
