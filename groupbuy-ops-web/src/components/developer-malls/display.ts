import { mallPermissions, type Invitation, type MallPermission, type Transfer } from '../../api/developer-malls'

export function permissionText(permissions: MallPermission[]) {
  return permissions.map(permission => mallPermissions[permission] ?? permission).join('、') || '基础访问'
}

export const invitationLabels: Record<Invitation['status'], string> = {
  PENDING: '待接受', ACCEPTED: '已接受', REVOKED: '已撤回', EXPIRED: '已过期',
}

export const transferLabels: Record<Transfer['status'], string> = {
  PENDING_REVIEW: '待核验', AWAITING_ACCEPTANCE: '待接任', ACCEPTED: '已接任',
  REJECTED: '已驳回', CANCELED: '已撤销',
}
