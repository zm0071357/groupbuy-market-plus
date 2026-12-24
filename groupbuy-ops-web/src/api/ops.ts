import { isInternalPlatform, platformName } from '../platform'

export type RoleCode = 'SUPER_ADMIN' | 'DEVELOPER' | 'OPERATOR' | 'INTERNAL_DEVELOPER'

export const ROLE_LABELS: Record<RoleCode, string> = {
  SUPER_ADMIN: '超级管理员',
  DEVELOPER: '开发者',
  OPERATOR: '运营',
  INTERNAL_DEVELOPER: '内部开发者',
}

export const USER_PERMISSIONS = {
  list: 'system:user:list',
  create: 'system:user:create',
  enable: 'system:user:enable',
  assignRoles: 'system:user:assign-role',
  resetPassword: 'system:user:reset-password',
  listRoles: 'system:role:list',
} as const

export const CONFIG_PERMISSIONS = {
  mallList: 'config:mall:list',
  activityEnforcement: 'activity:enforcement',
  mallUpdate: 'config:mall:update',
  mallRegister: 'config:mall:register',
  mallEnable: 'config:mall:enable',
  mallRotateCredential: 'config:mall:rotate-credential',
  dccList: 'config:dcc:list',
  dccUpdate: 'config:dcc:update',
} as const

export const WORKFLOW_PERMISSIONS = {
  applications: 'onboarding:application:list',
  reviewApplications: 'onboarding:application:review',
  shopApplications: 'onboarding:shop-application:list',
  reviewShopApplications: 'onboarding:shop-application:review',
  campaigns: 'campaign:list',
  writeCampaigns: 'campaign:write',
  reviewSubmissions: 'campaign:review',
} as const

export type ApplicationStatus = 'PENDING_REVIEW' | 'PENDING_ACTIVATION' | 'REJECTED' | 'ACTIVE'

export interface MallApplication {
  id: number
  mallId: string | null
  version: number
  openingPending: boolean
  name: string
  legalEntity: string | null
  website: string | null
  contactName: string
  contactInfo: string
  status: ApplicationStatus
  rejectionReason: string | null
  createdAt: string
  updatedAt: string
}

export type ShopApplicationStatus = 'PENDING_REVIEW' | 'REJECTED' | 'OPENED'

export interface ShopApplication {
  applicationId: number
  mallId: string
  externalShopId: string
  shopName: string
  phone: string
  email: string
  status: ShopApplicationStatus
  version: number
  rejectionReason: string | null
  shopAccountId: number | null
  createdAt: string
  updatedAt: string
}

export type CampaignStatus = 'DRAFT' | 'PUBLISHED' | 'ENDING' | 'ENDED'

export interface CampaignDraft {
  name: string
  mallIds: string[]
  registrationStart: string
  registrationEnd: string
  startTime: string
  endTime: string
  targetCount: number
  validMinutes: number
  rules: string
}

export interface Campaign extends CampaignDraft {
  id: number
  status: CampaignStatus
}

export type SubmissionStatus = 'PENDING' | 'REJECTED' | 'APPROVED' | 'ACTIVE' | 'FAILED' | 'OFFLINE'

export interface CampaignSubmission {
  id: number
  campaignId: number
  mallId: string
  merchantId: string
  goodsId: string
  memberPrice: string | number
  status: SubmissionStatus
  reason: string | null
  activityId: string | number | null
  submitterId: string
}

export type WorkbenchQueueStatus = 'PENDING_REVIEW' | 'PENDING_ACTIVATION'

export interface WorkbenchQueueItem {
  id: string
  name: string
  applicantName: string
  queuedAt: string
}

export interface WorkbenchQueuePage {
  items: WorkbenchQueueItem[]
  nextAfterId: string | null
}

export interface WorkbenchCounts {
  pendingReview: number
  pendingActivation: number
}

export type EnforcementActivityType = 'DAILY' | 'CAMPAIGN_SKU'
export type EnforcementStatus = 'SCHEDULED' | 'ACTIVATING' | 'ACTIVE' | 'PROCESSING' | 'TAKEN_DOWN'

interface EnforcementTarget {
  type: EnforcementActivityType
  id: string
  campaignId: string | null
  mallId: string
  merchantId: string
}

export interface EnforcementActivity extends EnforcementTarget {
  name: string
  status: EnforcementStatus
  skuId: string
  activityId: string | null
  reason?: string | null
  requestedAt?: string | null
  completedAt?: string | null
  operatorId?: string | null
}

export interface EnforcementPage {
  items: EnforcementActivity[]
  hasMore: boolean
}

export interface EnforcementFilters {
  mallId: string
  merchantId: string
  keyword: string
  type: EnforcementActivityType | ''
}

export type MallNotification = { notifyType: 'HTTP'; callbackUrl: string }
  | { notifyType: 'MQ' }

export interface MallConfig {
  mallId: string
  name: string
  enabled: boolean
  scope?: 'EXTERNAL' | 'INTERNAL'
  notifyType?: 'HTTP' | 'MQ'
  callbackUrl?: string | null
  mqExchange?: string | null
  mqRoutingKey?: string | null
  ownerAccountId?: number | null
  ownerDisplayName?: string | null
}

export interface InternalDeveloperOption {
  id: number
  username: string
  displayName: string
}

export interface MallCredential {
  mallId: string
  token: string
}

export type DccKey = 'downgradeSwitch' | 'cutRange' | 'scBlack' | 'paymentReportWindowSeconds'

export interface DccConfig {
  key: DccKey
  value: string
}

export interface PermissionNode {
  code: string
  label: string
  kind: string
  children: PermissionNode[]
}

export interface CurrentUser {
  id: number
  username: string
  displayName: string
  roles: RoleCode[]
  permissionCodes: string[]
  menus: PermissionNode[]
  email?: string | null
}

export interface UserAccount {
  id: number
  username: string
  displayName: string
  enabled: boolean
  roles: RoleCode[]
}

export interface RoleOption {
  code: RoleCode
  label: string
}

export interface CreateUserRequest {
  username: string
  displayName: string
  password: string
  roles: RoleCode[]
}

export type AccountType = 'OPERATOR' | 'MERCHANT'

interface PlatformLoginResult {
  token: string
  accountType: AccountType
  shopAccessToken?: string | null
}

export interface PlatformActivationChallenge {
  accountType: 'MERCHANT'
  token: null
  activationToken: string
  username: string
  email: string
}

interface OpsResponse<T> {
  code: string
  info: string
  data: T
}

export class OpsApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(message: string, status: number, code: string) {
    super(message)
    this.name = 'OpsApiError'
    this.status = status
    this.code = code
  }
}

const BASE_URL = '/ops/api/v1'
const PLATFORM_AUTH_URL = '/platform/api/v1/auth'
const SHOP_APPLICATIONS = '/shop-onboarding/applications'
const REQUEST_TIMEOUT_MS = 15_000

let bearerToken: string | null = null
let handleUnauthorized: (() => void) | undefined

export function setApiSession(token: string | null, onUnauthorized?: () => void) {
  bearerToken = token
  handleUnauthorized = onUnauthorized
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT'
  body?: unknown
  anonymous?: boolean
  authorizationToken?: string
  signal?: AbortSignal
}

function isEnvelope(value: unknown): value is OpsResponse<unknown> {
  return typeof value === 'object' && value !== null
    && 'code' in value && typeof value.code === 'string'
    && 'info' in value && typeof value.info === 'string'
    && 'data' in value
}

function invalidResponse(status = 200) {
  return new OpsApiError(`${platformName}返回的数据格式异常`, status, 'INVALID_RESPONSE')
}

function isSafeId(value: unknown): value is number {
  return typeof value === 'number' && Number.isSafeInteger(value) && value > 0
}

function isPermissionTree(value: unknown): value is PermissionNode[] {
  return Array.isArray(value) && value.every((node) =>
    node !== null && typeof node === 'object'
    && typeof node.code === 'string' && typeof node.label === 'string'
    && typeof node.kind === 'string' && isPermissionTree(node.children),
  )
}

async function request<T>(path: string, options: RequestOptions = {}, baseUrl = BASE_URL): Promise<T> {
  const tokenUsed = options.anonymous ? null : bearerToken
  const headers = new Headers({ Accept: 'application/json' })
  if (isInternalPlatform && baseUrl === BASE_URL) headers.set('X-Ops-Platform', 'INTERNAL')
  const authorizationToken = options.authorizationToken ?? tokenUsed
  if (authorizationToken) headers.set('Authorization', `Bearer ${authorizationToken}`)
  if (options.body !== undefined) headers.set('Content-Type', 'application/json')

  const controller = new AbortController()
  const abortRequest = () => controller.abort(options.signal?.reason)
  if (options.signal?.aborted) abortRequest()
  else options.signal?.addEventListener('abort', abortRequest, { once: true })

  const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS)
  let response: Response
  let payload: unknown
  try {
    response = await fetch(`${baseUrl}${path}`, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      signal: controller.signal,
      cache: 'no-store',
    })

    // 已退出或重新登录时，迟到的旧请求不能注销新会话。
    if (response.status === 401 && tokenUsed && bearerToken === tokenUsed) {
      handleUnauthorized?.()
    }

    try {
      payload = await response.json()
    } catch (error) {
      if (controller.signal.aborted) throw error
    }
  } catch (error) {
    if (options.signal?.aborted) throw options.signal.reason
    if (controller.signal.aborted) throw new OpsApiError('请求超时，请稍后重试', 0, 'TIMEOUT')
    throw new OpsApiError(`暂时无法连接${platformName}，请稍后重试`, 0, 'NETWORK_ERROR')
  } finally {
    clearTimeout(timeout)
    options.signal?.removeEventListener('abort', abortRequest)
  }

  if (response.status === 401 && !options.anonymous) {
    throw new OpsApiError('会话已失效，请重新登录', 401, 'E1002')
  }
  if (response.status === 403) throw new OpsApiError('没有操作权限', 403, 'E1003')
  if (response.status === 504 && isEnvelope(payload) && payload.code === 'E1007') {
    throw new OpsApiError(payload.info || '写入结果未知，请核对状态后再操作', 504, 'E1007')
  }
  if (response.status >= 500) {
    throw new OpsApiError(`${platformName}暂时不可用，请稍后重试`, response.status, 'E1000')
  }
  if (!isEnvelope(payload)) throw invalidResponse(response.status)
  if (!response.ok || payload.code !== '0000') {
    throw new OpsApiError(payload.info || '操作失败，请稍后重试', response.status, payload.code)
  }
  return payload.data as T
}

function userPath(id: number, action: 'enabled' | 'roles' | 'password') {
  if (!isSafeId(id)) throw new OpsApiError('账号标识无效', 400, 'E1001')
  return `/system/users/${id}/${action}`
}

function checkCurrentUser(user: CurrentUser | null): CurrentUser {
  if (!user || !isSafeId(user.id) || typeof user.username !== 'string'
    || typeof user.displayName !== 'string' || !Array.isArray(user.roles)
    || !Array.isArray(user.permissionCodes) || !Array.isArray(user.menus)) {
    throw invalidResponse()
  }
  return user
}

function workflowPath(base: string, id: number, action?: string) {
  if (!isSafeId(id)) throw new OpsApiError('记录标识无效', 400, 'E1001')
  return action ? `${base}/${id}/${action}` : `${base}/${id}`
}

async function workflowList<T extends { id: number }>(
  path: string, afterId: number, limit: number, filters: Record<string, string>, signal?: AbortSignal,
): Promise<T[]> {
  const query = new URLSearchParams({ afterId: String(afterId), limit: String(limit), ...filters })
  const rows = await request<T[]>(`${path}?${query}`, { signal })
  if (!Array.isArray(rows) || rows.some(row => !row || !isSafeId(row.id))) throw invalidResponse()
  return rows
}

function checkEnforcementActivity(item: EnforcementActivity | null): EnforcementActivity {
  if (!item || (item.type !== 'DAILY' && item.type !== 'CAMPAIGN_SKU')
    || typeof item.id !== 'string' || typeof item.mallId !== 'string' || typeof item.merchantId !== 'string'
    || typeof item.name !== 'string' || typeof item.skuId !== 'string' || !['SCHEDULED', 'ACTIVATING', 'ACTIVE', 'PROCESSING', 'TAKEN_DOWN'].includes(item.status)
    || (item.type === 'CAMPAIGN_SKU' && typeof item.campaignId !== 'string')) {
    throw invalidResponse()
  }
  return item
}

export const opsApi = {
  async loginInternal(username: string, password: string) {
    const result = await request<{ token: string; user: CurrentUser }>('/auth/login', {
      method: 'POST', anonymous: true, body: { username, password },
    })
    if (!result || typeof result.token !== 'string' || !result.token.trim()) throw invalidResponse()
    return { token: result.token, user: checkCurrentUser(result.user) }
  },

  async me() {
    return checkCurrentUser(await request<CurrentUser | null>('/auth/me'))
  },

  logout() {
    return request<null>('/auth/logout', { method: 'POST' })
  },

  sendEmailBindingCode(email: string) {
    return request<{ retryAfterSeconds: number }>('/auth/email/code', { method: 'POST', body: { email } })
  },

  bindEmail(email: string, code: string) {
    return request<null>('/auth/email/bind', { method: 'POST', body: { email, code } })
  },

  async listUsers(afterId: number, limit: number, signal?: AbortSignal) {
    if (!Number.isSafeInteger(afterId) || afterId < 0
      || !Number.isInteger(limit) || limit < 1 || limit > 100) {
      throw new OpsApiError('账号列表分页参数无效', 400, 'E1001')
    }
    const query = new URLSearchParams({ afterId: String(afterId), limit: String(limit) })
    const users = await request<UserAccount[]>(`/system/users?${query}`, { signal })
    if (!Array.isArray(users) || users.some(user => !user || !isSafeId(user.id))) {
      throw invalidResponse()
    }
    return users
  },

  async listRoles(signal?: AbortSignal) {
    const roles = await request<RoleOption[]>('/system/roles', { signal })
    if (!Array.isArray(roles) || roles.some(role => !role || typeof role.code !== 'string' || typeof role.label !== 'string')) {
      throw invalidResponse()
    }
    return isInternalPlatform ? roles : roles.filter(role => role.code !== 'INTERNAL_DEVELOPER')
  },

  async listPermissions(signal?: AbortSignal) {
    const permissions = await request<unknown>('/system/permissions', { signal })
    if (!isPermissionTree(permissions)) throw invalidResponse()
    return permissions
  },

  createUser(account: CreateUserRequest) {
    return request<UserAccount>('/system/users', {
      method: 'POST',
      body: account,
    })
  },

  setUserEnabled(id: number, enabled: boolean) {
    return request<null>(userPath(id, 'enabled'), { method: 'PUT', body: { enabled } })
  },

  assignUserRoles(id: number, roles: RoleCode[]) {
    return request<null>(userPath(id, 'roles'), { method: 'PUT', body: { roles } })
  },

  resetUserPassword(id: number, password: string) {
    return request<null>(userPath(id, 'password'), { method: 'PUT', body: { password } })
  },

  async listMalls(afterMallId: string, limit: number, signal?: AbortSignal) {
    const query = new URLSearchParams({ afterMallId, limit: String(limit) })
    const malls = await request<MallConfig[]>(`/config/malls?${query}`, { signal })
    if (!Array.isArray(malls) || malls.some(mall => !mall || typeof mall.mallId !== 'string'
      || typeof mall.name !== 'string' || typeof mall.enabled !== 'boolean'
      || (mall.ownerAccountId != null && !isSafeId(mall.ownerAccountId))
      || (mall.ownerDisplayName != null && typeof mall.ownerDisplayName !== 'string')
      || (isInternalPlatform ? mall.scope !== 'INTERNAL' : mall.scope !== undefined && mall.scope !== 'EXTERNAL'))) {
      throw invalidResponse()
    }
    return malls
  },

  async listInternalDevelopers(search: string, signal?: AbortSignal) {
    const query = new URLSearchParams({ query: search, limit: '20' })
    const accounts = await request<InternalDeveloperOption[]>(`/config/malls/internal-developers?${query}`, { signal })
    if (!Array.isArray(accounts) || accounts.some(account => !account || !isSafeId(account.id)
      || typeof account.username !== 'string' || typeof account.displayName !== 'string')) {
      throw invalidResponse()
    }
    return accounts
  },

  async getInternalMall(mallId: string, signal?: AbortSignal) {
    const mall = await request<MallConfig>(`/config/malls/${encodeURIComponent(mallId)}`, { signal })
    if (!mall || mall.scope !== 'INTERNAL' || mall.mallId !== mallId
      || typeof mall.name !== 'string' || typeof mall.enabled !== 'boolean'
      || (mall.notifyType !== 'HTTP' && mall.notifyType !== 'MQ')
      || (mall.callbackUrl != null && typeof mall.callbackUrl !== 'string')
      || (mall.mqExchange != null && typeof mall.mqExchange !== 'string')
      || (mall.mqRoutingKey != null && typeof mall.mqRoutingKey !== 'string')) {
      throw invalidResponse()
    }
    return mall
  },

  async registerMall(mall: { mallId: string; name: string; ownerAccountId?: number }) {
    return checkMallCredential(await request<MallCredential>('/config/malls', {
      method: 'POST', body: mall,
    }), mall.mallId)
  },

  updateMall(mallId: string, name: string) {
    return request<null>(`/config/malls/${encodeURIComponent(mallId)}/profile`, {
      method: 'PUT', body: { name },
    })
  },

  updateMallNotification(mallId: string, notification: MallNotification) {
    return request<null>(`/config/malls/${encodeURIComponent(mallId)}/notification`, {
      method: 'PUT', body: notification,
    })
  },

  setMallEnabled(mallId: string, enabled: boolean) {
    return request<null>(`/config/malls/${encodeURIComponent(mallId)}/enabled`, { method: 'PUT', body: { enabled } })
  },

  async rotateMallCredential(mallId: string) {
    const credential = await request<MallCredential>(`/config/malls/${encodeURIComponent(mallId)}/rotate-credential`, {
      method: 'POST',
    })
    return checkMallCredential(credential, mallId)
  },

  async listEnforcementActivities(filters: EnforcementFilters, page: number, signal?: AbortSignal) {
    const query = new URLSearchParams({ page: String(page), size: '20' })
    for (const [field, value] of Object.entries(filters)) {
      if (value) query.set(field, value)
    }
    const result = await request<EnforcementPage>(`/activity-enforcement?${query}`, { signal })
    if (!result || !Array.isArray(result.items) || typeof result.hasMore !== 'boolean') throw invalidResponse()
    result.items.forEach(checkEnforcementActivity)
    return result
  },

  async takeDownActivity({ type, id, campaignId, mallId, merchantId }: EnforcementTarget, reason: string) {
    const data = await request<EnforcementActivity>('/activity-enforcement/takedowns', {
      method: 'POST', body: { type, id, campaignId, mallId, merchantId, reason },
    })
    const result = checkEnforcementActivity(data)
    if (result.status !== 'PROCESSING' && result.status !== 'TAKEN_DOWN') throw invalidResponse()
    return result
  },

  getWorkbench(signal?: AbortSignal) {
    return request<WorkbenchCounts>('/workbench', { signal })
  },

  getWorkbenchQueue(status: WorkbenchQueueStatus, afterId: string | null, signal?: AbortSignal) {
    const query = new URLSearchParams({ status, limit: '20' })
    if (afterId) query.set('afterId', afterId)
    return request<WorkbenchQueuePage>('/workbench/queue?' + query, { signal })
  },

  listApplications(afterId: number, limit: number, status?: ApplicationStatus, signal?: AbortSignal) {
    return workflowList<MallApplication>('/onboarding/applications', afterId, limit, status ? { status } : {}, signal)
  },

  getApplication(id: number, signal?: AbortSignal) {
    return request<MallApplication>(workflowPath('/onboarding/applications', id), { signal })
  },

  reviewApplication(id: number, action: 'approve' | 'reject', version: number, reason?: string) {
    return request<MallApplication>(workflowPath('/onboarding/applications', id, action), {
      method: 'POST', body: action === 'reject' ? { reason, version } : { version },
    })
  },

  async listShopApplications(afterId: number, limit: number, status?: ShopApplicationStatus, signal?: AbortSignal) {
    const query = new URLSearchParams({ afterId: String(afterId), limit: String(limit) })
    if (status) query.set('status', status)
    const rows = await request<ShopApplication[]>(`${SHOP_APPLICATIONS}?${query}`, { signal })
    if (!Array.isArray(rows) || rows.some(row => !row || !isSafeId(row.applicationId))) throw invalidResponse()
    return rows
  },

  getShopApplication(id: number, signal?: AbortSignal) {
    return request<ShopApplication>(workflowPath(SHOP_APPLICATIONS, id), { signal })
  },

  async reviewShopApplication(id: number, action: 'approve' | 'reject', version: number, reason?: string) {
    const result = await request<ShopApplication>(workflowPath(SHOP_APPLICATIONS, id, action), {
      method: 'POST', body: action === 'reject' ? { reason, version } : { version },
    })
    if (result?.applicationId !== id || result.status !== (action === 'approve' ? 'OPENED' : 'REJECTED')) {
      throw new OpsApiError('审核结果暂未确认，请核对最新申请状态。', 0, 'INVALID_RESPONSE')
    }
    return result
  },

  listCampaigns(afterId: number, limit: number, signal?: AbortSignal) {
    return workflowList<Campaign>('/campaigns', afterId, limit, {}, signal)
  },

  getCampaign(id: number, signal?: AbortSignal) {
    return request<Campaign>(workflowPath('/campaigns', id), { signal })
  },

  saveCampaign(draft: CampaignDraft, id?: number) {
    return request<Campaign>(id === undefined ? '/campaigns' : workflowPath('/campaigns', id), {
      method: id === undefined ? 'POST' : 'PUT', body: draft,
    })
  },

  setCampaignStatus(id: number, action: 'publish' | 'end') {
    return request<Campaign>(workflowPath('/campaigns', id, action), { method: 'POST' })
  },

  listSubmissions(afterId: number, limit: number, status?: SubmissionStatus, campaignId?: number, signal?: AbortSignal) {
    const filters: Record<string, string> = {}
    if (status) filters.status = status
    if (campaignId !== undefined) filters.campaignId = String(campaignId)
    return workflowList<CampaignSubmission>('/campaign-submissions', afterId, limit, filters, signal)
  },

  getSubmission(id: number, signal?: AbortSignal) {
    return request<CampaignSubmission>(workflowPath('/campaign-submissions', id), { signal })
  },

  reviewSubmission(id: number, action: 'approve' | 'reject', reason?: string) {
    return request<CampaignSubmission>(workflowPath('/campaign-submissions', id, action), {
      method: 'POST', body: action === 'reject' ? { reason } : undefined,
    })
  },

  async listDcc(signal?: AbortSignal) {
    const settings = await request<DccConfig[]>('/config/dcc', { signal })
    if (!Array.isArray(settings) || settings.some(setting => !setting || typeof setting.key !== 'string'
      || typeof setting.value !== 'string')) {
      throw invalidResponse()
    }
    return settings
  },

  async updateDcc(key: DccKey, value: string) {
    const setting = await request<DccConfig>(`/config/dcc/${key}`, { method: 'PUT', body: { value } })
    if (!setting || setting.key !== key || typeof setting.value !== 'string') throw invalidResponse()
    return setting
  },
}

function checkPlatformLogin(result: PlatformLoginResult | PlatformActivationChallenge | null): PlatformLoginResult {
  if (!result || typeof result.token !== 'string' || !result.token.trim()
    || (result.accountType !== 'OPERATOR' && result.accountType !== 'MERCHANT')) {
    throw invalidResponse()
  }
  return result
}

export const platformApi = {
  async login(username: string, password: string) {
    const result = await request<PlatformLoginResult | null>('/login', {
      method: 'POST', anonymous: true, body: { username, password },
    }, PLATFORM_AUTH_URL)
    return checkPlatformLogin(result)
  },
  sendLoginCode(email: string) {
    return request<{ retryAfterSeconds: number }>('/login-code', {
      method: 'POST', anonymous: true, body: { email },
    }, PLATFORM_AUTH_URL)
  },
  async loginByEmail(email: string, code: string): Promise<PlatformLoginResult | PlatformActivationChallenge> {
    const result = await request<PlatformLoginResult | PlatformActivationChallenge | null>('/login-by-email', {
      method: 'POST', anonymous: true, body: { email, code },
    }, PLATFORM_AUTH_URL)
    if (result?.token === null && result.accountType === 'MERCHANT'
      && typeof result.activationToken === 'string' && result.activationToken.trim()
      && typeof result.username === 'string' && /^[0-9]{8}$/.test(result.username)
      && typeof result.email === 'string' && result.email === email) {
      return result
    }
    return checkPlatformLogin(result)
  },
  async activate(token: string, password: string) {
    const result = checkPlatformLogin(await request<PlatformLoginResult | null>('/activate', {
      method: 'POST', anonymous: true, authorizationToken: token, body: { password },
    }, PLATFORM_AUTH_URL))
    if (result.accountType !== 'MERCHANT') throw invalidResponse()
    return result
  },
}

function checkMallCredential(credential: MallCredential, mallId: string) {
  if (!credential || credential.mallId !== mallId || typeof credential.token !== 'string' || !credential.token.trim()) {
    throw invalidResponse()
  }
  return credential
}

export { request as requestOps }
