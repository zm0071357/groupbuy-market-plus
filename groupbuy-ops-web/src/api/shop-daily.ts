import type { ActivityCustomerRule } from './activity-customer-rule'
import type { ActivityAudience } from './audience-tags'
import { STRATEGY_LABELS, type Strategy } from './campaign'
import { requestShopWorkspace, ShopWorkspaceError, type WorkspacePage, type WorkspaceRequest } from './shop-workspace'

export const dailyPlayLabels = {
  ORDINARY: '普通拼团',
  LADDER: '阶梯团',
  OLD_BRINGS_NEW: '老带新',
  SKIP_GROUP: '免拼',
} as const

export const dailyStatusLabels = {
  DRAFT: '草稿',
  SCHEDULED: '待开场',
  ACTIVATING: '生效中',
  ACTIVE: '活动中',
  RESCHEDULE_REQUIRED: '待重新排期',
  ENDING: '结束处理中',
  ENDED: '已结束',
  FAILED: '未能开场',
} as const

export type DailyPlay = keyof typeof dailyPlayLabels
export type DailyStatus = keyof typeof dailyStatusLabels
export type Money = number | string

export interface ShopDailyActivityPolicy {
  allowedPlayTypes: DailyPlay[]
  allowedDiscountStrategies: Strategy[]
}

export function isDailyPlay(value: unknown): value is DailyPlay {
  return typeof value === 'string' && Object.hasOwn(dailyPlayLabels, value)
}

export function isDiscountStrategy(value: unknown): value is Strategy {
  return typeof value === 'string' && Object.hasOwn(STRATEGY_LABELS, value)
}

export interface DailyTier {
  minimumRealPaidCount?: number | null
  targetCount: number
  memberPrice: Money
  leaderPrice?: Money | null
}

export interface DailyActivityInput extends ActivityCustomerRule, ActivityAudience {
  skuId: string
  name: string
  playType: DailyPlay
  startTime: string
  endTime: string
  validMinutes: number
  userLimit: number
  tiers: DailyTier[]
  skipGroupPrice?: Money
  version?: number
}

export interface DailyActivity extends DailyActivityInput {
  id: string
  version: number
  status: DailyStatus
  goodsName: string
  originalPrice: Money
  activityId?: string | null
  reason?: string | null
}

export interface ShopSku {
  skuId: string
  name: string
  specification?: string | null
  imageUrl?: string | null
  originalPrice: Money
  status: string
}

interface SkuPage {
  items: ShopSku[]
  nextCursor?: string | null
}

const base = '/shop/daily-activities'
const path = (id: string) => base + '/' + encodeURIComponent(id)
type Options = WorkspaceRequest & { token: string }

export const shopDailyApi = {
  async activityPolicy(options: Options): Promise<ShopDailyActivityPolicy> {
    const { allowedPlayTypes, allowedDiscountStrategies } = await requestShopWorkspace<Partial<ShopDailyActivityPolicy>>(
      base + '/activity-policy', options,
    )
    if (!Array.isArray(allowedPlayTypes) || !allowedPlayTypes.every(isDailyPlay)
        || !Array.isArray(allowedDiscountStrategies) || !allowedDiscountStrategies.every(isDiscountStrategy)) {
      throw new ShopWorkspaceError(200, 'INVALID_RESPONSE')
    }
    return { allowedPlayTypes, allowedDiscountStrategies }
  },
  list(page: number, options: Options) {
    return requestShopWorkspace<WorkspacePage<DailyActivity>>(base + '?' + new URLSearchParams({ page: String(page), size: '20' }), options)
  },
  detail(id: string, options: Options) {
    return requestShopWorkspace<DailyActivity>(path(id), options)
  },
  search(keyword: string, cursor: string | null, options: Options) {
    const query = new URLSearchParams({ keyword, limit: '20' })
    if (cursor) query.set('cursor', cursor)
    return requestShopWorkspace<SkuPage>(base + '/skus?' + query, options)
  },
  create(body: DailyActivityInput, options: Options) {
    return requestShopWorkspace<DailyActivity>(base, { ...options, method: 'POST', body })
  },
  update(id: string, body: DailyActivityInput, options: Options) {
    return requestShopWorkspace<DailyActivity>(path(id), { ...options, method: 'PUT', body })
  },
  publish(id: string, version: number, options: Options) {
    return requestShopWorkspace<DailyActivity>(path(id) + '/publish', { ...options, method: 'POST', body: { version } })
  },
  end(id: string, version: number, options: Options) {
    return requestShopWorkspace<DailyActivity>(path(id) + '/end', { ...options, method: 'POST', body: { version } })
  },
}
