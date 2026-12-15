import { SUBMISSION_LABELS, type Campaign, type CampaignTier, type Strategy, type Submission } from '../../api/campaign'
import { formatPrice } from '../workflows/workflowDisplay'

export function phase(campaign: Campaign, now = Date.now()) {
  if (campaign.status === 'DRAFT') return '草稿'
  if (campaign.status === 'ENDED' || now >= Date.parse(campaign.endAt)) return '已结束'
  if (now >= Date.parse(campaign.startAt)) return '活动中'
  if (now >= Date.parse(campaign.enrollEnd)) return '报名已截止'
  if (now >= Date.parse(campaign.enrollStart)) return '报名中'
  return '待报名'
}

export function inEnrollment(campaign: Campaign, now = Date.now()) {
  return campaign.status === 'PUBLISHED'
    && now >= Date.parse(campaign.enrollStart) && now < Date.parse(campaign.enrollEnd)
}

export function submissionStatus(submission: Submission) {
  return submission.offlinePending ? '下架处理中' : SUBMISSION_LABELS[submission.status]
}

export function requiresThreshold(strategy: Strategy) {
  return strategy === 'MJ' || strategy === 'MZK'
}

export function isDiscountRate(strategy: Strategy) {
  return strategy === 'ZK' || strategy === 'MZK'
}

export function describeTier(tier: CampaignTier) {
  const threshold = requiresThreshold(tier.strategy) ? `满 ${formatPrice(tier.threshold ?? '')}，` : ''
  if (isDiscountRate(tier.strategy)) return `${threshold}${(Number(tier.amount) * 10).toFixed(3).replace(/\.?0+$/, '')} 折`
  return `${threshold}${tier.strategy === 'N' ? '拼团价' : '减'} ${formatPrice(tier.amount)}`
}

export function localShanghai(iso: string) {
  const time = Date.parse(iso)
  return Number.isFinite(time) ? new Date(time + 8 * 60 * 60_000).toISOString().slice(0, 16) : ''
}

export function instantShanghai(local: string) {
  return `${local}:00+08:00`
}
