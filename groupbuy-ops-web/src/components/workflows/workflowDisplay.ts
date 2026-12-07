import type { ApplicationStatus, CampaignStatus } from '../../api/ops'

export const applicationLabels: Record<ApplicationStatus, string> = {
  PENDING_REVIEW: '待审核',
  PENDING_OPEN: '待开通',
  REJECTED: '已驳回',
  OPENED: '已开通',
}

export const campaignLabels: Record<CampaignStatus, string> = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  ENDING: '结束处理中',
  ENDED: '已结束',
}

const formatter = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  hourCycle: 'h23',
})

export function formatWorkflowTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.valueOf()) ? '—' : formatter.format(date)
}

export function statusFilter<T extends string>(value: unknown, labels: Record<T, string>): T | undefined {
  return typeof value === 'string' && Object.hasOwn(labels, value) ? value as T : undefined
}
