import type { ActivityCustomerRule } from './activity-customer-rule'
import type { ActivityAudience } from './audience-tags'
import { requestMerchant } from './merchant'

export const PLAY_LABELS = {
  ORDINARY: '普通团',
  TIERED: '阶梯团',
  OLD_BRINGS_NEW: '老带新',
  SKIP_GROUP: '免拼',
} as const

export const STRATEGY_LABELS = {
  ZJ: '直减',
  MJ: '满减',
  ZK: '折扣',
  MZK: '满折扣',
  N: '固定价',
} as const

export const SUBMISSION_LABELS = {
  PENDING: '待审核',
  REJECTED: '已驳回',
  APPROVED: '待生效',
  AUDIT_TIMEOUT: '审核超时',
  WITHDRAWN: '已撤回',
  ACTIVE: '已生效',
  NOT_EFFECTIVE: '未生效',
  OFFLINE: '已下架',
} as const

export type Play = keyof typeof PLAY_LABELS
export type Strategy = keyof typeof STRATEGY_LABELS
export type SubmissionStatus = keyof typeof SUBMISSION_LABELS

export interface CampaignDraft extends ActivityCustomerRule, ActivityAudience {
  virtualGroupEnabled?: boolean
  name: string
  description: string
  enrollStart: string
  enrollEnd: string
  startAt: string
  endAt: string
  plays: Play[]
  strategies: Strategy[]
  minPeople: number
  maxPeople: number
  minMinutes: number
  maxMinutes: number
}

export type CampaignSaveInput = CampaignDraft | Pick<CampaignDraft, 'name' | 'description'>

export interface Campaign extends CampaignDraft {
  id: string
  status: 'DRAFT' | 'PUBLISHED' | 'ENDED'
}

export interface CampaignOptions {
  plays: Play[]
  strategies: Strategy[]
}

export interface CampaignAccess {
  mallId: string
  canPublish: boolean
  canReview: boolean
  canManageGrants: boolean
}

export interface CampaignGrant {
  accountId: string
  canPublish: boolean
  canReview: boolean
}

export interface CampaignTier {
  minimumRealPaidCount?: number | null
  people: number
  strategy: Strategy
  amount: string | number
  threshold: string | number | null
}

export interface SubmissionDraft {
  goodsId: string
  play: Play
  validMinutes: number
  tiers: CampaignTier[]
}

export interface Submission extends SubmissionDraft {
  id: string
  shopId: string
  status: SubmissionStatus
  reason: string | null
  activityId?: string | null
  offlinePending: boolean
}

export interface CampaignProduct {
  id: string
  goodsId: string
  name: string
  originalPrice: string | number
}

const mallPath = (mallId: string) => `/malls/${encodeURIComponent(mallId)}`
const shopsPath = (shopId: string) => `/shops/${encodeURIComponent(shopId)}`
const campaignPath = (base: string, id?: string) =>
  `${base}/campaigns${id === undefined ? '' : `/${encodeURIComponent(id)}`}`
const submissionsPath = (base: string, id: string, submissionId?: string) =>
  `${campaignPath(base, id)}/submissions${submissionId === undefined ? '' : `/${encodeURIComponent(submissionId)}`}`

function list<T>(path: string, afterId: string, limit: number, signal?: AbortSignal) {
  return requestMerchant<T[]>(`${path}?${new URLSearchParams({ afterId, limit: String(limit) })}`, { signal })
}

export const campaignApi = {
  access(signal?: AbortSignal) {
    return requestMerchant<CampaignAccess[]>('/campaign-access', { signal })
  },
  grants(mallId: string, afterId: string, limit: number, signal?: AbortSignal) {
    return list<CampaignGrant>(`${mallPath(mallId)}/campaign-grants`, afterId, limit, signal)
  },
  updateGrant(mallId: string, grant: CampaignGrant) {
    return requestMerchant<void>(`${mallPath(mallId)}/campaign-grants`, { method: 'PUT', body: grant })
  },
  listMall(mallId: string, after: string, limit: number, signal?: AbortSignal) {
    return list<Campaign>(campaignPath(mallPath(mallId)), after, limit, signal)
  },
  options(mallId: string, signal?: AbortSignal) {
    return requestMerchant<CampaignOptions>(`${campaignPath(mallPath(mallId))}/options`, { signal })
  },
  save(mallId: string, draft: CampaignSaveInput, id?: string) {
    return requestMerchant<Campaign>(campaignPath(mallPath(mallId), id), {
      method: id ? 'PUT' : 'POST', body: draft,
    })
  },
  changeStatus(mallId: string, id: string, action: 'publish' | 'end') {
    return requestMerchant<Campaign>(`${campaignPath(mallPath(mallId), id)}/${action}`, { method: 'POST' })
  },
  listMallSubmissions(mallId: string, id: string, after: string, limit: number, signal?: AbortSignal) {
    return list<Submission>(submissionsPath(mallPath(mallId), id), after, limit, signal)
  },
  review(mallId: string, id: string, submissionId: string, approved: boolean, reason?: string) {
    return requestMerchant<Submission>(`${submissionsPath(mallPath(mallId), id, submissionId)}/review`, {
      method: 'POST', body: { approved, reason },
    })
  },
  mallOffline(mallId: string, id: string, submissionId: string) {
    return requestMerchant<Submission>(`${submissionsPath(mallPath(mallId), id, submissionId)}/offline`, { method: 'POST' })
  },
  listShop(shopId: string, after: string, limit: number, signal?: AbortSignal) {
    return list<Campaign>(campaignPath(shopsPath(shopId)), after, limit, signal)
  },
  listShopSubmissions(shopId: string, id: string, after: string, limit: number, signal?: AbortSignal) {
    return list<Submission>(submissionsPath(shopsPath(shopId), id), after, limit, signal)
  },
  listShopProducts(shopId: string, after: string, limit: number, signal?: AbortSignal) {
    return list<CampaignProduct>(`${shopsPath(shopId)}/campaign-products`, after, limit, signal)
  },
  submit(shopId: string, id: string, draft: SubmissionDraft) {
    return requestMerchant<Submission>(submissionsPath(shopsPath(shopId), id), { method: 'PUT', body: draft })
  },
  changeShopSubmission(shopId: string, id: string, submissionId: string, action: 'withdraw' | 'offline') {
    return requestMerchant<Submission>(`${submissionsPath(shopsPath(shopId), id, submissionId)}/${action}`, { method: 'POST' })
  },
}
