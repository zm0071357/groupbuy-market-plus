import type { MallEndpointConfig } from '../../api/developer-malls'

export interface EndpointDraft {
  url: string
  bearerEnabled: boolean
  credential: string
}

export function createEndpointDraft(config?: MallEndpointConfig): EndpointDraft {
  return { url: config?.url ?? '', bearerEnabled: config?.bearerEnabled ?? false, credential: '' }
}

export function hasEndpointEdits(draft: EndpointDraft, config?: MallEndpointConfig): boolean {
  return draft.url !== (config?.url ?? '')
    || draft.bearerEnabled !== (config?.bearerEnabled ?? false)
    || draft.credential.length > 0
}

export function requiresEndpointCredential(
  draft: EndpointDraft, config: MallEndpointConfig | undefined, globalEnabled: boolean,
): boolean {
  return (globalEnabled || draft.bearerEnabled) && (!config?.credentialConfigured || draft.url !== config.url)
}

export function validateEndpointConfiguration(
  draft: EndpointDraft, config: MallEndpointConfig | undefined, globalEnabled: boolean, urlLabel: string,
): string {
  if (draft.url.length > 1024) return `${urlLabel}最多 1024 个字符。`
  const invalidUrl = `请输入完整的 HTTPS ${urlLabel}。`
  if (!draft.url.startsWith('https://')) return invalidUrl
  let url: URL
  try {
    url = new URL(draft.url)
  } catch {
    return invalidUrl
  }
  if (url.username || url.password || /[?#]/.test(draft.url)) {
    return `${urlLabel}不能包含登录信息、查询参数或片段。`
  }
  if (!draft.credential && requiresEndpointCredential(draft, config, globalEnabled)) {
    return `请填写${urlLabel}对应的服务凭证。`
  }
  if (draft.credential && (draft.credential.length < 32 || draft.credential.length > 512
    || !/^[A-Za-z0-9._~+\/-]+=*$/.test(draft.credential))) {
    return '服务凭证须为 32 至 512 个符合 Bearer 格式的字符。'
  }
  return ''
}
