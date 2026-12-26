export const standardServices = [
  { id: 'shop-auth', label: '店铺授权核验', path: '/shop/authorize' },
  { id: 'shop-profile', label: '店铺资料查询', path: '/shop/profile' },
  { id: 'sku-search', label: 'SKU 搜索', path: '/sku/search' },
  { id: 'sku-verify', label: 'SKU 复核', path: '/sku/verify' },
  { id: 'customer-eligibility', label: '用户资格查询', path: '/customer/eligibility' },
] as const

export interface ServiceItem {
  endpoint: string
  currentUrl: string | null
  proposedUrl: string | null
  bearerEnabled: boolean
  credentialConfigured: boolean
  allowed: boolean
  effectiveBearer: boolean
  credentialAction: 'AUTO' | 'KEEP' | 'REPLACE'
  issues: string[]
}
export interface StandardSnapshot {
  revision: string
  items: ServiceItem[]
  globalEnabled: boolean
  canApply: boolean
  suggestedCallbackUrl: string | null
  template: string | null
}

export function standardAddresses(value: string): Record<string, string> | null {
  if (!/^https:\/\/[a-zA-Z0-9.\[\]:-]+(?:\/[a-zA-Z0-9._-]+)*\/?$/.test(value)
    || /\/(?:\.|\.\.)(?:\/|$)/.test(value)) return null
  try {
    const parsed = new URL(value)
    if (!parsed.hostname || parsed.port === '0') return null
  } catch { return null }
  const base = value.replace(/\/$/, '')
  const urls: Record<string, string> = {}
  for (const service of standardServices) {
    urls[service.id] = base + service.path
    if (urls[service.id].length > 1024) return null
  }
  urls['trade-notify'] = base + '/trade/notify'
  return urls
}

export function buildDraft(snapshot: StandardSnapshot, baseUrl: string, includeCustomer: boolean,
  enableGlobalBearer: boolean, enabled: Record<string, boolean>, replace: Record<string, boolean>) {
  const urls = standardAddresses(baseUrl)
  if (!urls) return null
  const endpoints: Record<string, { bearerEnabled: boolean; credentialAction: 'REPLACE' | 'AUTO' }> = {}
  for (const { id } of standardServices) {
    if (id === 'customer-eligibility' && !includeCustomer) continue
    const item = snapshot.items.find(it => it.endpoint === id)
    if (!item) return null
    const bearerEnabled = enabled[id] ?? item.bearerEnabled
    const required = (bearerEnabled || snapshot.globalEnabled || enableGlobalBearer)
      && (item.currentUrl !== urls[id] || !item.credentialConfigured)
    endpoints[id] = { bearerEnabled, credentialAction: replace[id] || required ? 'REPLACE' : 'AUTO' }
  }
  return { version: 'v1', revision: snapshot.revision, baseUrl, includeCustomer, enableGlobalBearer, endpoints }
}

export function credentialError(value: string) {
  return value?.length >= 32 && value.length <= 512 && /^[A-Za-z0-9._~+/-]+=*$/.test(value)
    ? '' : '请填写 32 至 512 位的服务凭证，不含 Bearer 前缀。'
}
