import { ShopWorkspaceError } from '../../api/shop-workspace'

export const orderStatuses: Record<string, string> = {
  CREATE: '待支付', COMPLETE: '已支付', SETTLED: '结算完成', REFUND: '已退单', CLOSE: '已关闭',
}
export const teamStatuses: Record<string, string> = {
  PROGRESS: '拼团中', COMPLETE: '已成团', FAIL: '未成团', COMPLETE_REFUND: '成团后有退单', EXPIRED: '已超时，待处理',
}
export const campaignStatuses: Record<string, string> = {
  DRAFT: '草稿', PUBLISHED: '已发布', ENDED: '已结束', ACTIVE: '在售', SCHEDULED: '待开场', ENROLLING: '报名中',
}
export const submissionStatuses: Record<string, string> = {
  DRAFT: '草稿', PENDING: '待审核', APPROVED: '审核通过', REJECTED: '已驳回', WITHDRAWN: '已撤回',
  AUDIT_TIMEOUT: '审核超时', NOT_EFFECTIVE: '未生效', PROCESSING: '生效中', ACTIVE: '在售', LIVE: '在售', PUBLISHED: '在售', FAILED: '未能生效', OFFLINE: '已下架', WAITING_VERIFICATION: '待复核', ENDING: '下架确认中', ENDED: '已结束',
}
export const shopEligibilityLabels: Record<string, string> = {
  ACTIVE: '资格有效', SUSPENDED: '资格已暂停', UNKNOWN: '暂未确认',
}

const dateTime = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
})

export function formatOperationsTime(value?: string | null) {
  const date = value ? Date.parse(value) : NaN
  return Number.isFinite(date) ? dateTime.format(date) : '—'
}

export function orderMoney(value?: string | number | null) {
  if (value === null || value === undefined || value === '') return '—'
  const amount = Number(value)
  return Number.isFinite(amount) ? new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY' }).format(amount) : '—'
}

export function dayStart(value: string) {
  const timestamp = /^\d{4}-\d{2}-\d{2}$/.test(value) ? Date.parse(value + 'T00:00:00+08:00') : NaN
  return Number.isFinite(timestamp) ? new Date(timestamp).toISOString() : undefined
}

export function dayAfter(value: string) {
  const start = dayStart(value)
  return start ? new Date(Date.parse(start) + 86400000).toISOString() : undefined
}

export function isScopeExpired(failure: unknown) {
  return failure instanceof ShopWorkspaceError && (failure.status === 401 || failure.status === 403)
}

export function operationsError(failure: unknown, fallback: string) {
  if (failure instanceof ShopWorkspaceError && failure.code === 'SHOP_AUTHORIZATION_UNAVAILABLE') {
    return '暂时无法核验商城授权，请稍后重试。'
  }
  if (failure instanceof ShopWorkspaceError && failure.status === 400) {
    return failure.info || '查询条件无效，请核对后重试。'
  }
  if (failure instanceof ShopWorkspaceError && failure.status === 404) {
    return '这条记录不存在或已不可访问。'
  }
  return fallback
}

/** 虚拟成团展示原判定人数，退款后的当前人数继续由 completeCount 提供。 */
export function teamProgress(team: { targetCount: number; completeCount: number; virtualCompleted: boolean; virtualCompletedCount: number }) {
  if (team.virtualCompleted) {
    return `实付 ${team.targetCount - team.virtualCompletedCount} 人，补足 ${team.virtualCompletedCount} 人`
  }
  return `${team.completeCount} / ${team.targetCount} 人`
}
