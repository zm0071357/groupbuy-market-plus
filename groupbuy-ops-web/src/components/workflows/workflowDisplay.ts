import type { ApplicationStatus, CampaignStatus, ShopApplicationStatus, SubmissionStatus } from '../../api/ops'

export const applicationLabels: Record<ApplicationStatus, string> = {
  PENDING_REVIEW: '待审核',
  PENDING_ACTIVATION: '登记待确认',
  REJECTED: '已驳回',
  ACTIVE: '已接入',
}

export const shopApplicationLabels: Record<ShopApplicationStatus, string> = {
  PENDING_REVIEW: '待审核',
  REJECTED: '已驳回',
  OPENED: '已开通',
}

export const campaignLabels: Record<CampaignStatus, string> = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  ENDING: '结束处理中',
  ENDED: '已结束',
}

export const submissionLabels: Record<SubmissionStatus, string> = {
  PENDING: '待审核',
  REJECTED: '已驳回',
  APPROVED: '待生效',
  ACTIVE: '已生效',
  FAILED: '发布失败',
  OFFLINE: '已下架',
}

const formatter = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  hourCycle: 'h23',
})

export function formatWorkflowTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.valueOf()) ? '—' : formatter.format(date)
}

export function formatPrice(value: string | number) {
  const numeric = Number(value)
  return Number.isFinite(numeric) ? `¥${numeric.toFixed(2)}` : '—'
}

export function statusFilter<T extends string>(value: unknown, labels: Record<T, string>): T | undefined {
  return typeof value === 'string' && Object.hasOwn(labels, value) ? value as T : undefined
}
