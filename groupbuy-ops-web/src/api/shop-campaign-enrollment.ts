import type { ActivityAudience } from './audience-tags'
import type { Strategy } from './campaign'
import { requestMerchant } from './merchant'
import type { DailyPlay, Money, ShopSku } from './shop-daily'
import { requestShopWorkspace, type WorkspacePage, type WorkspaceRequest } from './shop-workspace'

export interface WorkspaceCampaign extends ActivityAudience {
  id: string
  name: string
  description?: string | null
  status: 'PUBLISHED' | 'ENDED'
  enrollStart: string
  enrollEnd: string
  startAt: string
  endAt: string
  plays: DailyPlay[]
  strategies: Strategy[]
  minPeople: number
  maxPeople: number
  minMinutes: number
  maxMinutes: number
  submittedSkus?: number
  virtualGroupEnabled?: boolean
}

export interface WorkspaceCampaignTier {
  minimumRealPaidCount?: number | null
  targetCount: number
  memberPrice: Money
  leaderPrice?: Money | null
  strategy: Strategy
  amount?: Money | null
  threshold?: Money | null
}

export interface WorkspaceCampaignOffer {
  skuId: string
  playType: DailyPlay
  validMinutes: number
  tiers: WorkspaceCampaignTier[]
  skipGroupPrice?: Money | null
  originalPrice?: Money | null
  goodsName?: string | null
  submittedAt?: string | null
}

export interface WorkspaceCampaignSubmission {
  id: string
  campaignId: string
  campaignName?: string | null
  skuId: string
  goodsName?: string | null
  shopName?: string | null
  merchantId?: string | null
  version: number
  status: string
  reviewStatus?: string | null
  reason?: string | null
  reviewReason?: string | null
  activityId?: string | null
  approvedOffer?: WorkspaceCampaignOffer | null
  pendingOffer?: WorkspaceCampaignOffer | null
  submittedAt?: string | null
  startAt?: string | null
  endAt?: string | null
  canSubmit?: boolean
  canWithdraw?: boolean
  canOffline?: boolean
}

export type ReviewType = 'FIRST' | 'REVISION'

const shopBase = '/shop/campaigns'
const segment = encodeURIComponent
const shopCampaign = (id: string) => shopBase + '/' + segment(id)
const shopSubmissions = (id: string) => shopCampaign(id) + '/submissions'
const mallSubmissions = (mallId: string, campaignId: string) =>
  '/malls/' + segment(mallId) + '/campaigns/' + segment(campaignId) + '/workspace-submissions'
const workspacePage = (page: number) => new URLSearchParams({ page: String(page), size: '20' })

export const shopCampaignEnrollment = {
  campaigns(page: number, options: WorkspaceRequest) {
    const query = workspacePage(page)
    query.set('status', 'available')
    return requestShopWorkspace<WorkspacePage<WorkspaceCampaign>>(shopBase + '?' + query, options)
  },
  campaign(campaignId: string, options: WorkspaceRequest) {
    return requestShopWorkspace<WorkspaceCampaign>(shopCampaign(campaignId), options)
  },
  submissions(page: number, options: WorkspaceRequest, campaignId?: string) {
    const path = campaignId === undefined ? shopBase + '/submissions' : shopSubmissions(campaignId)
    return requestShopWorkspace<WorkspacePage<WorkspaceCampaignSubmission>>(path + '?' + workspacePage(page), options)
  },
  search(campaignId: string, keyword: string, cursor: string | null, options: WorkspaceRequest) {
    const query = new URLSearchParams({ keyword, limit: '20' })
    if (cursor) query.set('cursor', cursor)
    return requestShopWorkspace<{ items: ShopSku[]; nextCursor?: string | null }>(shopCampaign(campaignId) + '/skus?' + query, options)
  },
  submit(campaignId: string, body: WorkspaceCampaignOffer & { version?: number }, options: WorkspaceRequest) {
    return requestShopWorkspace<WorkspaceCampaignSubmission>(shopSubmissions(campaignId), { ...options, method: 'POST', body })
  },
  change(campaignId: string, item: WorkspaceCampaignSubmission, kind: 'withdraw' | 'offline', options: WorkspaceRequest) {
    return requestShopWorkspace<WorkspaceCampaignSubmission>(shopSubmissions(campaignId) + '/' + segment(item.id) + '/' + kind, {
      ...options, method: 'POST', body: { version: item.version },
    })
  },
}

export const mallCampaignEnrollment = {
  submissions(mallId: string, campaignId: string, page: number, reviewType: ReviewType | '', signal: AbortSignal) {
    const query = workspacePage(page)
    if (reviewType) query.set('reviewType', reviewType)
    return requestMerchant<WorkspacePage<WorkspaceCampaignSubmission>>(mallSubmissions(mallId, campaignId) + '?' + query, { signal })
  },
  review(mallId: string, campaignId: string, item: WorkspaceCampaignSubmission, approved: boolean, reason: string) {
    return requestMerchant<WorkspaceCampaignSubmission>(mallSubmissions(mallId, campaignId) + '/' + segment(item.id) + '/review', {
      method: 'POST', body: { approved, reason: reason || undefined, version: item.version },
    })
  },
  offline(mallId: string, campaignId: string, item: WorkspaceCampaignSubmission) {
    return requestMerchant<WorkspaceCampaignSubmission>(mallSubmissions(mallId, campaignId) + '/' + segment(item.id) + '/offline', {
      method: 'POST', body: { version: item.version },
    })
  },
}
