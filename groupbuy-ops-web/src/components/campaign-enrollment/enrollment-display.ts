import { STRATEGY_LABELS, SUBMISSION_LABELS } from '../../api/campaign'
import type { WorkspaceCampaign, WorkspaceCampaignSubmission, WorkspaceCampaignTier } from '../../api/shop-campaign-enrollment'

const reviewLabels: Record<string, string> = {
  PENDING: '改价待复审', APPROVED: '复审通过', REJECTED: '复审驳回', TIMEOUT: '复审超时',
}

const enrollmentLabels: Record<string, string> = {
  ...SUBMISSION_LABELS, APPROVED: '已通过 · 待生效', WAITING_VERIFICATION: '待复核', ENDING: '下架确认中', ENDED: '已结束',
}

export function enrollmentStatus(item: WorkspaceCampaignSubmission) {
  return enrollmentLabels[item.status] ?? '状态待确认'
}

export function hasCurrentApproval(item: WorkspaceCampaignSubmission | null | undefined) {
  return item?.status === 'APPROVED' && item.approvedOffer != null
}

export function revisionStatus(item: WorkspaceCampaignSubmission) {
  return item.approvedOffer && item.reviewStatus ? reviewLabels[item.reviewStatus] : undefined
}

export function withinEnrollment(campaign: WorkspaceCampaign, now: number) {
  return campaign.status === 'PUBLISHED' && now >= Date.parse(campaign.enrollStart) && now < Date.parse(campaign.enrollEnd)
}

export function beforeCampaignOpening(campaign: WorkspaceCampaign, now: number) {
  return campaign.status === 'PUBLISHED' && now < Date.parse(campaign.startAt)
}

export function tierRule(tier: WorkspaceCampaignTier) {
  const strategy = STRATEGY_LABELS[tier.strategy]
  if (!strategy) return '—'
  const threshold = tier.threshold == null ? '' : `满 ${Number(tier.threshold).toFixed(2)} 元 `
  const amount = tier.amount == null ? '' : tier.strategy === 'ZK' || tier.strategy === 'MZK'
    ? ` ${Number((Number(tier.amount) * 10).toFixed(4))} 折`
    : ` ${Number(tier.amount).toFixed(2)} 元`
  return threshold + strategy + amount
}
