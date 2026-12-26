import type { StandardSnapshot } from '../components/developer-malls/standard-endpoints'
import { MerchantApiError, requestMerchant } from './merchant'
import { OpsApiError, requestOps } from './ops'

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

interface SkuServiceInput {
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

type Request = <T>(path: string, options: { method?: 'PUT'; body?: object; signal?: AbortSignal }) => Promise<T>

const mallEndpoints = {
  shopAuthorization: { suffix: '/shop-authorization', urlField: 'verificationUrl' },
  shopDirectory: { suffix: '/shop-directory', urlField: 'directoryUrl' },
  customerProfile: { suffix: '/customer-profile-service', urlField: 'profileUrl' },
} as const

function createMallServicesApi(request: Request, basePath: string, invalidResponse: (setting: string) => Error) {
  function loadOrSave<T>(mallId: string, suffix: string, signal?: AbortSignal, body?: object) {
    const path = `${basePath}/${encodeURIComponent(mallId)}${suffix}`
    return request<T>(path, body ? { method: 'PUT', body, signal } : { signal })
  }

  async function endpoint(mallId: string, kind: MallEndpointKind, signal?: AbortSignal, input?: MallEndpointInput) {
    const { suffix, urlField } = mallEndpoints[kind]
    const data = await loadOrSave<Record<string, unknown>>(mallId, suffix, signal, input
      ? { [urlField]: input.url, credential: input.credential, bearerEnabled: input.bearerEnabled }
      : undefined)
    const url = data?.[urlField]
    if ((url !== null && typeof url !== 'string') || typeof data?.credentialConfigured !== 'boolean'
      || typeof data.bearerEnabled !== 'boolean') {
      throw invalidResponse('服务配置')
    }
    return { url, credentialConfigured: data.credentialConfigured, bearerEnabled: data.bearerEnabled }
  }

  async function sku(mallId: string, signal?: AbortSignal, input?: SkuServiceInput): Promise<SkuServiceConfig> {
    const config = await loadOrSave<SkuServiceConfig>(mallId, '/sku-service', signal, input)
    if (!config || (config.searchUrl !== null && typeof config.searchUrl !== 'string')
      || (config.verifyUrl !== null && typeof config.verifyUrl !== 'string')
      || typeof config.searchCredentialConfigured !== 'boolean' || typeof config.verifyCredentialConfigured !== 'boolean'
      || typeof config.searchBearerEnabled !== 'boolean' || typeof config.verifyBearerEnabled !== 'boolean') {
      throw invalidResponse('商品服务配置')
    }
    return config
  }

  async function bearer(mallId: string, signal?: AbortSignal, input?: MallBearerPolicy): Promise<MallBearerPolicy> {
    const policy = await loadOrSave<MallBearerPolicy>(mallId, '/bearer-policy', signal, input)
    if (typeof policy?.globalEnabled !== 'boolean') throw invalidResponse('Bearer 设置')
    return policy
  }

  return {
    getBearerPolicy: (mallId: string, signal?: AbortSignal) => bearer(mallId, signal),
    saveBearerPolicy: (mallId: string, globalEnabled: boolean, signal?: AbortSignal) =>
      bearer(mallId, signal, { globalEnabled }),
    getMallEndpoint: (mallId: string, kind: MallEndpointKind, signal?: AbortSignal) =>
      endpoint(mallId, kind, signal),
    saveMallEndpoint: (mallId: string, kind: MallEndpointKind, input: MallEndpointInput, signal?: AbortSignal) =>
      endpoint(mallId, kind, signal, input),
    getSkuService: (mallId: string, signal?: AbortSignal) => sku(mallId, signal),
    saveSkuService: (mallId: string, body: SkuServiceInput, signal?: AbortSignal) => sku(mallId, signal, body),
  }
}

export type MallServicesApi = ReturnType<typeof createMallServicesApi>

export const developerMallServicesApi = createMallServicesApi(requestMerchant, '/developer-malls', setting =>
  new MerchantApiError(`开放平台返回的${setting}异常，请稍后重试。`, 200, 'INVALID_RESPONSE'))

const sdkPath = (mallId: string) => `/developer-malls/${encodeURIComponent(mallId)}/sdk-configuration`

async function standardRequest(path: string, signal: AbortSignal, method?: 'POST' | 'PUT', body?: object) {
  const data = await requestMerchant<StandardSnapshot>(path, { signal, method, body })
  if (!data || typeof data.revision !== 'string' || !Array.isArray(data.items)
      || data.items.length !== 5 || typeof data.canApply !== 'boolean' || typeof data.globalEnabled !== 'boolean') {
    throw new MerchantApiError('商城服务配置响应不完整，请刷新后核对。', 200, 'INVALID_RESPONSE')
  }
  return data
}

export const standardSetupApi = {
  snapshot: (id: string, signal: AbortSignal) => standardRequest(sdkPath(id), signal),
  preview: (id: string, draft: object, signal: AbortSignal) => standardRequest(sdkPath(id) + '/preview', signal, 'POST', draft),
  apply: (id: string, input: object, signal: AbortSignal) => standardRequest(sdkPath(id), signal, 'PUT', input),
}

export const internalMallServicesApi = createMallServicesApi(requestOps, '/config/malls', setting =>
  new OpsApiError(`内部平台返回的${setting}异常，请稍后重试。`, 200, 'INVALID_RESPONSE'))
