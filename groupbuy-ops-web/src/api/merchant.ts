export interface MerchantUser {
  id: number
  email: string
  username: string
  role: string
  landingPath: string
}

interface AuthResult {
  token: string
  user: MerchantUser
  username: string
}

export type ApplicationState = 'PENDING_REVIEW' | 'REJECTED' | 'PENDING_OPEN' | 'OPENED'

export interface ApplicationInput {
  name: string
  contactName: string
  contactInfo: string
  callbackUrl: string
}

export interface MallApplication extends ApplicationInput {
  id: number
  version: number
  mallId: string | null
  status: ApplicationState
  rejectionReason: string | null
  openingPending: boolean
  createdAt: string
  updatedAt: string
}

export interface Shop {
  shopAccountId: string
  mallId: string
  externalShopId: string
  shopName: string
}

export interface ShopPage {
  items: Shop[]
  nextAfter: string | null
}

export class MerchantApiError extends Error {
  constructor(message: string, readonly status: number, readonly code: string, readonly data?: unknown) {
    super(message)
    this.name = 'MerchantApiError'
  }
}

const BASE = '/merchant/api/v1'
const APPLICATIONS = '/onboarding/applications'
const SHOPS = '/shops'
let token: string | null = null
let expireSession: (() => void) | undefined

export function setMerchantToken(value: string | null, onUnauthorized?: () => void) {
  token = value
  expireSession = onUnauthorized
}

interface RequestOptions {
  method?: 'POST' | 'PUT'
  body?: unknown
  anonymous?: boolean
  signal?: AbortSignal
  submissionId?: string
}

function isEnvelope(value: unknown): value is { code: string; info: string; data: unknown } {
  return typeof value === 'object' && value !== null
    && 'code' in value && typeof value.code === 'string'
    && 'info' in value && typeof value.info === 'string'
    && 'data' in value
}

export async function requestMerchant<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const currentToken = options.anonymous ? null : token
  const headers = new Headers({ Accept: 'application/json' })
  if (currentToken) headers.set('Authorization', `Bearer ${currentToken}`)
  if (options.body !== undefined) headers.set('Content-Type', 'application/json')
  if (options.submissionId) headers.set('X-Submission-Id', options.submissionId)

  const signal = AbortSignal.timeout(15_000)
  const requestSignal = options.signal ? AbortSignal.any([options.signal, signal]) : signal
  let response: Response
  let payload: unknown
  try {
    response = await fetch(BASE + path, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      signal: requestSignal,
      cache: 'no-store',
      redirect: 'error',
    })
    if (response.status === 401 && currentToken && currentToken === token) expireSession?.()
    payload = await response.json()
  } catch (failure) {
    if (options.signal?.aborted) throw failure
    if (failure instanceof SyntaxError) {
      throw new MerchantApiError('开放平台返回的数据格式异常，请稍后重试。', 0, 'INVALID_RESPONSE')
    }
    throw new MerchantApiError('暂时无法连接开放平台，请稍后重试。', 0, 'NETWORK_ERROR')
  }

  if (!isEnvelope(payload)) {
    throw new MerchantApiError('开放平台返回的数据格式异常，请稍后重试。', response.status, 'INVALID_RESPONSE')
  }
  if (!response.ok || payload.code !== '0000') {
    throw new MerchantApiError(payload.info || '操作失败，请稍后重试。', response.status, payload.code, payload.data)
  }
  return payload.data as T
}

export function errorMessage(failure: unknown, fallback: string) {
  return failure instanceof MerchantApiError ? failure.message : fallback
}

function isShopId(value: unknown): value is string {
  return typeof value === 'string' && /^[1-9][0-9]*$/.test(value)
}

function isShop(value: Shop | null): value is Shop {
  return Boolean(value && isShopId(value.shopAccountId)
    && typeof value.mallId === 'string' && typeof value.externalShopId === 'string'
    && typeof value.shopName === 'string')
}

function invalidShopResponse() {
  return new MerchantApiError('开放平台返回的商铺信息异常，请稍后重试。', 200, 'INVALID_RESPONSE')
}

async function fetchShops(path: string, after: string | null, signal?: AbortSignal) {
  const query = after ? `?${new URLSearchParams({ after })}` : ''
  const page = await requestMerchant<ShopPage>(path + query, { signal })
  if (!page || !Array.isArray(page.items) || !page.items.every(isShop)
    || (page.nextAfter !== null && (!isShopId(page.nextAfter) || page.nextAfter === after))) {
    throw invalidShopResponse()
  }
  return page
}

async function fetchShop(shopAccountId: string, options?: RequestOptions, accept = false) {
  if (!isShopId(shopAccountId)) {
    throw new MerchantApiError('商铺账号编号无效。', 400, 'INVALID_SHOP_ID')
  }
  const path = `${SHOPS}/${shopAccountId}${accept ? '/accept' : ''}`
  const shop = await requestMerchant<Shop>(path, options)
  if (!isShop(shop) || shop.shopAccountId !== shopAccountId) throw invalidShopResponse()
  return shop
}

export const merchantApi = {
  sendCode(email: string) {
    return requestMerchant<{ retryAfterSeconds: number }>('/auth/registration-code', {
      method: 'POST', anonymous: true, body: { email },
    })
  },
  register(email: string, verificationCode: string, password: string) {
    return requestMerchant<AuthResult>('/auth/register', {
      method: 'POST', anonymous: true, body: { email, verificationCode, password },
    })
  },
  resendRegistrationNotice(email: string, password: string) {
    return requestMerchant<null>('/auth/registration-notice', {
      method: 'POST', anonymous: true, body: { email, password },
    })
  },
  async me() {
    const user = await requestMerchant<MerchantUser | null>('/auth/me')
    if (!user || !Number.isSafeInteger(user.id) || user.id < 1 || typeof user.email !== 'string'
      || typeof user.username !== 'string' || typeof user.role !== 'string' || typeof user.landingPath !== 'string') {
      throw new MerchantApiError('开放平台返回的账号信息异常，请稍后重试。', 200, 'INVALID_RESPONSE')
    }
    return user
  },
  logout() {
    return requestMerchant<null>('/auth/logout', { method: 'POST' })
  },
  listShops(after: string | null, signal?: AbortSignal) {
    return fetchShops(SHOPS, after, signal)
  },
  listPendingShops(after: string | null, signal?: AbortSignal) {
    return fetchShops(`${SHOPS}/pending`, after, signal)
  },
  getShop(shopAccountId: string, signal?: AbortSignal) {
    return fetchShop(shopAccountId, { signal })
  },
  acceptShop(shopAccountId: string, shopAccessToken: string) {
    return fetchShop(shopAccountId, { method: 'POST', body: { shopAccessToken } }, true)
  },
  listApplications(afterId: number, limit: number, signal?: AbortSignal) {
    const query = new URLSearchParams({ afterId: String(afterId), limit: String(limit) })
    return requestMerchant<MallApplication[]>(`${APPLICATIONS}?${query}`, { signal })
  },
  getApplication(id: number, signal?: AbortSignal) {
    return requestMerchant<MallApplication>(`${APPLICATIONS}/${id}`, { signal })
  },
  createApplication(input: ApplicationInput, submissionId: string) {
    return requestMerchant<MallApplication>(APPLICATIONS, { method: 'POST', body: input, submissionId })
  },
  resubmitApplication(id: number, input: ApplicationInput, version: number) {
    return requestMerchant<MallApplication>(`${APPLICATIONS}/${id}/resubmit`, { method: 'POST', body: { ...input, version } })
  },
  updateCallback(id: number, callbackUrl: string, version: number) {
    return requestMerchant<MallApplication>(`${APPLICATIONS}/${id}/callback`, { method: 'PUT', body: { callbackUrl, version } })
  },
}
