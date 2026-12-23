import { requestMerchant } from './merchant'
import { requestShopWorkspace } from './shop-workspace'

export interface AudienceTagInput {
  tagName: string
  enabled: boolean
  availableToShops: boolean
}

export interface AudienceTag extends AudienceTagInput {
  tagId: string
}

export interface AudienceTagPage {
  items: AudienceTag[]
  nextCursor: string | null
}

export type AudienceTagMatchMode = 'ANY' | 'ALL'

export interface ActivityAudience {
  requiredAudienceTagIds?: string[] | null
  audienceTagMatchMode?: AudienceTagMatchMode | null
  requiredAudienceTagId?: string | null
  requiredAudienceTagName?: string | null
}

export function activityAudienceTagIds(audience?: ActivityAudience | null): string[] {
  if (audience?.requiredAudienceTagIds != null) return [...new Set(audience.requiredAudienceTagIds)]
  return audience?.requiredAudienceTagId ? [audience.requiredAudienceTagId] : []
}

export function activityAudienceMatchMode(audience?: ActivityAudience | null): AudienceTagMatchMode {
  return audience?.audienceTagMatchMode === 'ALL' ? 'ALL' : 'ANY'
}

export function activityAudienceSummary(audience?: ActivityAudience | null): string {
  const ids = activityAudienceTagIds(audience)
  if (!ids.length) return '不限人群'
  if (ids.length === 1) {
    return ids[0] === audience?.requiredAudienceTagId ? audience.requiredAudienceTagName || ids[0] : ids[0]
  }
  const requirement = activityAudienceMatchMode(audience) === 'ALL' ? '满足全部标签' : '满足任一标签'
  return requirement + ' · ' + ids.join('、')
}

export type LoadAudienceTags = (keyword: string, cursor: string | null, signal: AbortSignal) => Promise<AudienceTagPage>

const operationsPath = '/mall/audience-tags'

function query(keyword: string, cursor: string | null) {
  const params = new URLSearchParams({ limit: '20' })
  if (keyword) params.set('keyword', keyword)
  if (cursor) params.set('cursor', cursor)
  return '?' + params
}

export const audienceTagsApi = {
  list(token: string, keyword: string, cursor: string | null, signal: AbortSignal, interactive: boolean) {
    return requestShopWorkspace<AudienceTagPage>(operationsPath + query(keyword, cursor) + '&includeDisabled=true', { token, signal, interactive })
  },
  create(token: string, body: AudienceTag, signal: AbortSignal) {
    return requestShopWorkspace<AudienceTag>(operationsPath, { token, method: 'POST', body, signal, interactive: true })
  },
  update(token: string, tagId: string, body: AudienceTagInput, signal: AbortSignal) {
    return requestShopWorkspace<AudienceTag>(operationsPath + '/' + encodeURIComponent(tagId),
      { token, method: 'PUT', body, signal, interactive: true })
  },
  forCampaign(mallId: string, keyword: string, cursor: string | null, signal: AbortSignal) {
    return requestMerchant<AudienceTagPage>('/malls/' + encodeURIComponent(mallId) + '/campaigns/audience-tags' + query(keyword, cursor),
      { signal })
  },
  forShop(token: string, keyword: string, cursor: string | null, signal: AbortSignal) {
    return requestShopWorkspace<AudienceTagPage>('/shop/audience-tags' + query(keyword, cursor),
      { token, signal, interactive: true })
  },
}
