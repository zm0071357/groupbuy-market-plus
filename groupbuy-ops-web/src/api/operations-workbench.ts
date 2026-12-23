import type { Strategy } from './campaign'
import { isDiscountStrategy, type DailyActivity, type Money } from './shop-daily'
import { requestShopWorkspace, ShopWorkspaceError, type WorkspacePage, type WorkspaceRequest } from './shop-workspace'

export interface MallWorkspaceSession {
  workspaceToken: string
  mallId: string
  mallName: string
  idleTimeoutSeconds: number
}

export interface CustomerEligibilityRule {
  newCustomerDays: number
  maxCompletedOrders: number
}

export const maxCustomerEligibilityRuleValue = 2_147_483_647

export function isCustomerEligibilityRuleValue(value: unknown, minimum: number): value is number {
  return typeof value === 'number' && Number.isInteger(value)
    && value >= minimum && value <= maxCustomerEligibilityRuleValue
}

export const maxSkipGroupThreshold = 2_147_483_647

export function isSkipGroupThreshold(value: unknown): value is number {
  return typeof value === 'number' && Number.isInteger(value) && value >= 1 && value <= maxSkipGroupThreshold
}

export interface MallSkipGroupRule {
  enabled: boolean
  requiredOrders: number
}

export const mallActivityPlayTypes = ['ORDINARY', 'LADDER', 'OLD_BRINGS_NEW'] as const
type MallActivityPlay = (typeof mallActivityPlayTypes)[number]

export interface MallActivityPolicy {
  enabledPlayTypes: MallActivityPlay[]
  enabledDiscountStrategies: Strategy[]
}

function isMallActivityPlay(value: unknown): value is MallActivityPlay {
  return mallActivityPlayTypes.some(play => play === value)
}

export interface MallDailyActivity extends DailyActivity {
  merchantId: string
  shopName: string | null
}

export interface WorkbenchCampaign {
  id: string
  name: string
  status: string
  startTime: string
  endTime: string
  participatingShops: number
  activeSkus: number
}

export interface WorkbenchSubmission {
  id: string
  merchantId: string
  shopName: string | null
  skuId: string
  status: string
  activityId: string | null
  reason?: string | null
}

export interface WorkbenchShop {
  merchantId: string
  externalShopId: string
  shopName: string | null
  shopEligibility: string | null
  activeActivities: number
  activeTeams: number
}

export interface WorkbenchTeam {
  teamId: string
  merchantId: string
  shopName: string | null
  activityId: string
  activityName: string | null
  status: string
  targetCount: number
  completeCount: number
  startedAt: string
  endTime: string
}

export interface WorkbenchOrder {
  outTradeNo: string
  merchantId: string
  shopName: string | null
  activityId: string
  activityName: string | null
  teamId: string
  payPrice: Money | null
  lockedAt: string
  status: string
  teamStatus: string | null
}

export interface ShopHome {
  attention: DailyActivity[]
  upcoming: DailyActivity[]
  active: DailyActivity[]
}

type PageQuery = {
  page: number
  size?: number
  merchantId?: string
  activityId?: string
  teamId?: string
  outTradeNo?: string
  status?: string
  from?: string
  to?: string
}
type Options = WorkspaceRequest & { token: string }
const mallSessionKey = 'groupbuy.mall-workspace.session'

function isMallSession(value: unknown): value is MallWorkspaceSession {
  return typeof value === 'object' && value !== null
    && 'workspaceToken' in value && typeof value.workspaceToken === 'string' && Boolean(value.workspaceToken)
    && 'mallId' in value && typeof value.mallId === 'string'
    && 'mallName' in value && typeof value.mallName === 'string'
}

export function restoreMallSession(): MallWorkspaceSession | null {
  try {
    const value: unknown = JSON.parse(sessionStorage.getItem(mallSessionKey) ?? 'null')
    return isMallSession(value) ? value : null
  } catch {
    return null
  }
}

export function storeMallSession(session: MallWorkspaceSession | null) {
  try {
    if (session) sessionStorage.setItem(mallSessionKey, JSON.stringify(session))
    else sessionStorage.removeItem(mallSessionKey)
  } catch {
    // 禁用浏览器存储时，仍保留本页内存中的授权。
  }
}

function page<T>(path: string, query: PageQuery, options: Options) {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries({ size: 20, ...query })) {
    if (value !== undefined && value !== '') params.set(key, String(value))
  }
  return requestShopWorkspace<WorkspacePage<T>>(`${path}?${params}`, options)
}

async function customerEligibilityRule(options: Options, body?: CustomerEligibilityRule): Promise<CustomerEligibilityRule> {
  const data = await requestShopWorkspace<Partial<CustomerEligibilityRule>>('/mall/customer-eligibility-rule',
    body === undefined ? options : { ...options, method: 'PUT', body })
  const { newCustomerDays, maxCompletedOrders } = data
  if (!isCustomerEligibilityRuleValue(newCustomerDays, 1) || !isCustomerEligibilityRuleValue(maxCompletedOrders, 0)) {
    throw new ShopWorkspaceError(200, 'INVALID_RESPONSE')
  }
  return { newCustomerDays, maxCompletedOrders }
}

async function skipGroupThreshold(options: Options, body?: MallSkipGroupRule): Promise<MallSkipGroupRule> {
  const data = await requestShopWorkspace<Partial<MallSkipGroupRule>>('/mall/skip-group-threshold',
    body === undefined ? options : { ...options, method: 'PUT', body })
  const { enabled, requiredOrders } = data
  if (typeof enabled !== 'boolean' || !isSkipGroupThreshold(requiredOrders)) {
    throw new ShopWorkspaceError(200, 'INVALID_RESPONSE')
  }
  return { enabled, requiredOrders }
}

async function mallActivityPolicy(options: Options, body?: MallActivityPolicy): Promise<MallActivityPolicy> {
  const data = await requestShopWorkspace<Partial<MallActivityPolicy>>('/mall/activity-policy',
    body === undefined ? options : { ...options, method: 'PUT', body })
  const { enabledPlayTypes, enabledDiscountStrategies } = data
  if (!Array.isArray(enabledPlayTypes) || !enabledPlayTypes.every(isMallActivityPlay)
      || !Array.isArray(enabledDiscountStrategies) || !enabledDiscountStrategies.every(isDiscountStrategy)) {
    throw new ShopWorkspaceError(200, 'INVALID_RESPONSE')
  }
  return { enabledPlayTypes, enabledDiscountStrategies }
}

export const operationsWorkbench = {
  async exchange(launchCode: string, signal: AbortSignal) {
    const data = await requestShopWorkspace<unknown>('/mall-sso/exchanges', { launchCode, signal })
    if (!isMallSession(data)) throw new ShopWorkspaceError(200, 'INVALID_RESPONSE')
    return data
  },
  getCustomerEligibilityRule: (options: Options) => customerEligibilityRule(options),
  saveCustomerEligibilityRule: (body: CustomerEligibilityRule, options: Options) => customerEligibilityRule(options, body),
  getSkipGroupThreshold: (options: Options) => skipGroupThreshold(options),
  saveSkipGroupThreshold: (body: MallSkipGroupRule, options: Options) => skipGroupThreshold(options, body),
  getMallActivityPolicy: (options: Options) => mallActivityPolicy(options),
  saveMallActivityPolicy: (body: MallActivityPolicy, options: Options) => mallActivityPolicy(options, body),
  daily: (query: PageQuery, options: Options) => page<MallDailyActivity>('/mall/daily-activities', query, options),
  dailyDetail: (id: string, options: Options) =>
    requestShopWorkspace<MallDailyActivity>('/mall/daily-activities/' + encodeURIComponent(id), options),
  campaigns: (query: PageQuery, options: Options) => page<WorkbenchCampaign>('/mall/campaigns', query, options),
  submissions: (id: string, query: PageQuery, options: Options) =>
    page<WorkbenchSubmission>(`/mall/campaigns/${encodeURIComponent(id)}/submissions`, query, options),
  shops: (query: PageQuery, options: Options) => page<WorkbenchShop>('/mall/shops', query, options),
  teams: (query: PageQuery, options: Options) => page<WorkbenchTeam>('/mall/teams', query, options),
  mallOrders: (query: PageQuery, options: Options) => page<WorkbenchOrder>('/mall/orders', query, options),
  shopHome: (options: Options) => requestShopWorkspace<ShopHome>('/shop/home', options),
  shopOrders: (query: Omit<PageQuery, 'merchantId'>, options: Options) => page<WorkbenchOrder>('/shop/orders', query, options),
}
