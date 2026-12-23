import { MerchantApiError, requestMerchant } from './merchant'
import { requestOps, type MallCredential } from './ops'

export const mallPermissions = {
  CONFIGURATION: '接入配置',
  INTEGRATION: '接口联调',
  LOGS: '查看接入日志',
  CREDENTIAL: '管理接口密钥',
} as const

export type MallPermission = keyof typeof mallPermissions

export interface DeveloperMall {
  mallId: string
  mallName: string
  owner: boolean
  permissions: MallPermission[]
}

export type MallEndpointKind = 'shopAuthorization' | 'shopDirectory' | 'customerProfile'

export interface MallEndpointConfig {
  url: string | null
  credentialConfigured: boolean
  bearerEnabled: boolean
}

interface MallEndpointInput {
  url: string
  bearerEnabled: boolean
  credential?: string
}

export interface SkuServiceConfig {
  searchUrl: string | null
  verifyUrl: string | null
  searchCredentialConfigured: boolean
  verifyCredentialConfigured: boolean
  searchBearerEnabled: boolean
  verifyBearerEnabled: boolean
}

export interface SkuServiceInput {
  searchUrl?: string
  verifyUrl?: string
  searchCredential?: string
  verifyCredential?: string
  searchBearerEnabled?: boolean
  verifyBearerEnabled?: boolean
}

interface MallBearerPolicy {
  globalEnabled: boolean
}

export interface MallMember {
  accountId: string
  displayName: string
  owner: boolean
  permissions: MallPermission[]
}

export interface Invitation {
  id: string
  mallId: string
  mallName: string
  email: string
  permissions: MallPermission[]
  expiresAt: string
  status: 'PENDING' | 'ACCEPTED' | 'REVOKED' | 'EXPIRED'
}

export interface Transfer {
  id: string
  mallId: string
  mallName: string
  type: 'NORMAL' | 'RECOVERY'
  status: 'PENDING_REVIEW' | 'AWAITING_ACCEPTANCE' | 'ACCEPTED' | 'REJECTED' | 'CANCELED'
  fromAccountId: string
  toAccountId: string
  evidence: string | null
  reviewNote: string | null
  createdAt: string
}

export interface CursorPage<T> {
  items: T[]
  nextAfter: string | null
}

const malls = '/developer-malls'
const recovery = '/developer-mall-recovery'
const mallPath = (mallId: string) => `${malls}/${encodeURIComponent(mallId)}`
const part = encodeURIComponent
const query = (after: string, status?: string) => new URLSearchParams({ after, limit: '30', ...(status ? { status } : {}) })

function merchantPage<T>(path: string, after: string, signal?: AbortSignal) {
  return requestMerchant<CursorPage<T>>(`${path}?${query(after)}`, { signal })
}

const mallEndpoints = {
  shopAuthorization: { suffix: '/shop-authorization', urlField: 'verificationUrl' },
  shopDirectory: { suffix: '/shop-directory', urlField: 'directoryUrl' },
  customerProfile: { suffix: '/customer-profile-service', urlField: 'profileUrl' },
} as const

async function requestMallEndpoint(mallId: string, kind: MallEndpointKind, signal?: AbortSignal,
  input?: MallEndpointInput): Promise<MallEndpointConfig> {
  const { suffix, urlField } = mallEndpoints[kind]
  const path = mallPath(mallId) + suffix
  const data = await requestMerchant<Record<string, unknown>>(path, input
    ? { method: 'PUT', body: { [urlField]: input.url, credential: input.credential, bearerEnabled: input.bearerEnabled }, signal }
    : { signal })
  const url = data?.[urlField]
  if ((url !== null && typeof url !== 'string') || typeof data?.credentialConfigured !== 'boolean'
    || typeof data.bearerEnabled !== 'boolean') {
    throw new MerchantApiError('开放平台返回的服务配置异常，请稍后重试。', 200, 'INVALID_RESPONSE')
  }
  return { url, credentialConfigured: data.credentialConfigured, bearerEnabled: data.bearerEnabled }
}

async function requestSkuService(mallId: string, signal?: AbortSignal, input?: SkuServiceInput): Promise<SkuServiceConfig> {
  const config = await requestMerchant<SkuServiceConfig>(mallPath(mallId) + '/sku-service',
    input ? { method: 'PUT', body: input, signal } : { signal })
  if (!config || (config.searchUrl !== null && typeof config.searchUrl !== 'string')
    || (config.verifyUrl !== null && typeof config.verifyUrl !== 'string')
    || typeof config.searchCredentialConfigured !== 'boolean' || typeof config.verifyCredentialConfigured !== 'boolean'
    || typeof config.searchBearerEnabled !== 'boolean' || typeof config.verifyBearerEnabled !== 'boolean') {
    throw new MerchantApiError('开放平台返回的商品服务配置异常，请稍后重试。', 200, 'INVALID_RESPONSE')
  }
  return config
}

async function requestBearerPolicy(mallId: string, signal?: AbortSignal, input?: MallBearerPolicy): Promise<MallBearerPolicy> {
  const policy = await requestMerchant<MallBearerPolicy>(mallPath(mallId) + '/bearer-policy',
    input ? { method: 'PUT', body: input, signal } : { signal })
  if (typeof policy?.globalEnabled !== 'boolean') {
    throw new MerchantApiError('开放平台返回的 Bearer 设置异常，请稍后重试。', 200, 'INVALID_RESPONSE')
  }
  return policy
}

export const developerMallsApi = {
  list: (after: string, signal?: AbortSignal) => merchantPage<DeveloperMall>(malls, after, signal),
  get: (mallId: string, signal?: AbortSignal) => requestMerchant<DeveloperMall>(mallPath(mallId), { signal }),
  getBearerPolicy: (mallId: string, signal?: AbortSignal) => requestBearerPolicy(mallId, signal),
  saveBearerPolicy: (mallId: string, globalEnabled: boolean, signal?: AbortSignal) =>
    requestBearerPolicy(mallId, signal, { globalEnabled }),
  getMallEndpoint: (mallId: string, kind: MallEndpointKind, signal?: AbortSignal) =>
    requestMallEndpoint(mallId, kind, signal),
  saveMallEndpoint: (mallId: string, kind: MallEndpointKind, input: MallEndpointInput, signal?: AbortSignal) =>
    requestMallEndpoint(mallId, kind, signal, input),
  getSkuService: (mallId: string, signal?: AbortSignal) =>
    requestSkuService(mallId, signal),
  saveSkuService: (mallId: string, body: SkuServiceInput, signal?: AbortSignal) =>
    requestSkuService(mallId, signal, body),
  members: (mallId: string, after: string, signal?: AbortSignal) => merchantPage<MallMember>(`${mallPath(mallId)}/members`, after, signal),
  setPermissions(mallId: string, accountId: string, permissions: MallPermission[]) {
    return requestMerchant<void>(`${mallPath(mallId)}/members/${part(accountId)}`, { method: 'PUT', body: { permissions } })
  },
  removeMember(mallId: string, accountId: string) {
    return requestMerchant<void>(`${mallPath(mallId)}/members/${part(accountId)}`, { method: 'DELETE' })
  },
  invitations: (after: string, signal?: AbortSignal) => merchantPage<Invitation>(`${malls}/invitations`, after, signal),
  mallInvitations: (mallId: string, after: string, signal?: AbortSignal) => merchantPage<Invitation>(`${mallPath(mallId)}/invitations`, after, signal),
  sendInvitation(mallId: string, email: string, permissions: MallPermission[]) {
    return requestMerchant<Invitation>(`${mallPath(mallId)}/invitations`, { method: 'POST', body: { email, permissions } })
  },
  acceptInvitation(id: string) {
    return requestMerchant<void>(`${malls}/invitations/${part(id)}/accept`, { method: 'POST' })
  },
  revokeInvitation(mallId: string, id: string) {
    return requestMerchant<void>(`${mallPath(mallId)}/invitations/${part(id)}`, { method: 'DELETE' })
  },
  transfers: (after: string, signal?: AbortSignal) => merchantPage<Transfer>(`${malls}/transfers`, after, signal),
  mallTransfers: (mallId: string, after: string, signal?: AbortSignal) => merchantPage<Transfer>(`${mallPath(mallId)}/transfers`, after, signal),
  startTransfer(mallId: string, accountId: string) {
    return requestMerchant<Transfer>(`${mallPath(mallId)}/transfers`, { method: 'POST', body: { accountId } })
  },
  acceptTransfer(id: string) {
    return requestMerchant<void>(`${malls}/transfers/${part(id)}/accept`, { method: 'POST' })
  },
  cancelTransfer(mallId: string, id: string) {
    return requestMerchant<void>(`${mallPath(mallId)}/transfers/${part(id)}/cancel`, { method: 'POST' })
  },
  requestRecovery(mallId: string, evidence: string) {
    return requestMerchant<Transfer>(`${malls}/recovery-requests`, { method: 'POST', body: { mallId, evidence } })
  },
  recoveryRequests: (after: string, signal?: AbortSignal) => merchantPage<Transfer>(`${malls}/recovery-requests`, after, signal),
  async issueCredential(mallId: string) {
    const result = await requestMerchant<MallCredential>(`${mallPath(mallId)}/credential`, { method: 'POST' })
    if (result?.mallId !== mallId || typeof result.token !== 'string' || !result.token.trim()) {
      throw new MerchantApiError('无法确认密钥签发结果，请核对后再操作。', 200, 'INVALID_RESPONSE')
    }
    return result
  },
}

export const mallRecoveryApi = {
  list: (after: string, status: Transfer['status'] | 'ALL', signal?: AbortSignal) =>
    requestOps<CursorPage<Transfer>>(`${recovery}?${query(after, status)}`, { signal }),
  review(id: string, approved: boolean, reason: string) {
    return requestOps<void>(`${recovery}/${part(id)}/review`, { method: 'POST', body: { approved, reason } })
  },
}
