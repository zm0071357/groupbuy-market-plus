import { ShopWorkspaceError } from '../../api/shop-workspace'
import type { DailyActivity, Money } from '../../api/shop-daily'
import type { Strategy } from '../../api/campaign'

export const maxPrice = 999_999.99
export const maxTiers = 10

const quoteTime = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
})
const decimal = /^\d+(?:\.\d{1,2})?$/
const sessionErrorCodes = ['MALL_LOGIN_INVALID', 'SHOP_SESSION_INVALID', 'SHOP_ACCESS_DENIED', 'SHOP_AUTHORIZATION_CHANGED']

export function money(value: Money) {
  const amount = Number(value)
  return Number.isFinite(amount) ? '¥' + amount.toFixed(2) : '—'
}

export function formatDailyTime(value: string) {
  const date = Date.parse(value)
  return Number.isNaN(date) ? '—' : quoteTime.format(date)
}

export function toBeijingInput(value: string) {
  const date = Date.parse(value)
  return Number.isNaN(date) ? '' : new Date(date + 8 * 3_600_000).toISOString().slice(0, 16)
}

export function fromBeijingInput(value: string) {
  const timestamp = Date.parse(value + ':00+08:00')
  return Number.isNaN(timestamp) ? null : new Date(timestamp).toISOString()
}

export function isWorkspaceSessionFailure(failure: unknown) {
  return failure instanceof ShopWorkspaceError && (failure.status === 401 || sessionErrorCodes.includes(failure.code))
}

export function dailyFailure(failure: unknown, fallback: string) {
  if (failure instanceof ShopWorkspaceError) {
    if (failure.code === 'SHOP_AUTHORIZATION_UNAVAILABLE') return '暂时无法核验店铺授权，请稍后重试。'
    if (failure.info && failure.status >= 400 && failure.status < 500) return failure.info
  }
  return fallback
}

export function canEditDaily(activity: DailyActivity) {
  return activity.status === 'DRAFT' || activity.status === 'RESCHEDULE_REQUIRED' || activity.status === 'FAILED'
    || (activity.status === 'SCHEDULED' && Date.parse(activity.startTime) > Date.now())
}

export function canPublishDaily(activity: DailyActivity) {
  return (activity.status === 'DRAFT' || activity.status === 'RESCHEDULE_REQUIRED' || activity.status === 'FAILED')
    && Date.parse(activity.startTime) > Date.now()
}

export function isPrice(value: string) {
  return decimal.test(value) && Number(value) >= .01 && Number(value) <= maxPrice
}

export const pricingOptions = {
  REDUCTION: '直减',
  FULL_REDUCTION: '满减',
  DISCOUNT: '折扣',
  FULL_DISCOUNT: '满折',
  FIXED: 'N 元购',
} as const

export type PricingRule = keyof typeof pricingOptions

export const pricingRuleByStrategy: Record<Strategy, PricingRule> = {
  ZJ: 'REDUCTION',
  MJ: 'FULL_REDUCTION',
  ZK: 'DISCOUNT',
  MZK: 'FULL_DISCOUNT',
  N: 'FIXED',
}

export function estimatePrice(base: Money, rule: PricingRule, value: string, threshold: string) {
  if (!isPrice(String(base)) || !decimal.test(value) || Number(value) <= 0) return null
  const baseCents = Math.round(Number(base) * 100)
  if (rule === 'FULL_REDUCTION' || rule === 'FULL_DISCOUNT') {
    if (!isPrice(threshold)) return null
    if (baseCents < Math.round(Number(threshold) * 100)) return (baseCents / 100).toFixed(2)
  }
  let result
  if (rule === 'DISCOUNT' || rule === 'FULL_DISCOUNT') {
    if (Number(value) > 100) return null
    result = Math.round((baseCents * Math.round(Number(value) * 100)) / 10_000)
  } else {
    if (!isPrice(value)) return null
    const adjustment = Math.round(Number(value) * 100)
    result = rule === 'FIXED' ? adjustment : baseCents - adjustment
  }
  return (Math.min(baseCents, Math.max(1, result)) / 100).toFixed(2)
}
