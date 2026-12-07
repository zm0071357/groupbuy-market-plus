import { ClipboardCheck, ClipboardList, KeyRound, LayoutDashboard, ListTree, Megaphone, Shield, SlidersHorizontal, Store, Users } from 'lucide-vue-next'
import { CONFIG_PERMISSIONS, USER_PERMISSIONS, WORKFLOW_PERMISSIONS } from './api/ops'

export const SYSTEM_NAVIGATION = [
  {
    name: 'users', path: 'system/users', label: '用户管理', icon: Users,
    permission: USER_PERMISSIONS.list, menuCode: 'system:user',
  },
  {
    name: 'roles', path: 'system/roles', label: '角色管理', icon: Shield,
    permission: USER_PERMISSIONS.listRoles, menuCode: 'system:role',
  },
  {
    name: 'permissions', path: 'system/permissions', label: '权限管理', icon: KeyRound,
    permission: USER_PERMISSIONS.listRoles, menuCode: null,
  },
  {
    name: 'menus', path: 'system/menus', label: '菜单管理', icon: ListTree,
    permission: USER_PERMISSIONS.listRoles, menuCode: null,
  },
] as const

const WORKBENCH_NAVIGATION = [
  {
    name: 'dashboard', path: 'workbench/overview', label: '运营概览', icon: LayoutDashboard,
    permission: WORKFLOW_PERMISSIONS.applications, alternatePermission: WORKFLOW_PERMISSIONS.reviewSubmissions, menuCode: 'workbench:dashboard',
  },
] as const

const ONBOARDING_NAVIGATION = [
  {
    name: 'applications', path: 'onboarding/applications', label: '入驻申请', icon: ClipboardList,
    permission: WORKFLOW_PERMISSIONS.applications, menuCode: 'onboarding:application',
  },
  {
    name: 'mall-config', path: 'config/malls', label: '已接入商城', icon: Store,
    permission: CONFIG_PERMISSIONS.mallList, menuCode: 'config:mall',
  },
] as const

const CAMPAIGN_NAVIGATION = [
  {
    name: 'campaigns', path: 'operations/campaigns', label: '平台大促', icon: Megaphone,
    permission: WORKFLOW_PERMISSIONS.campaigns, menuCode: 'campaign:activity',
  },
  {
    name: 'submissions', path: 'operations/campaign-submissions', label: '商品报名审核', icon: ClipboardCheck,
    permission: WORKFLOW_PERMISSIONS.reviewSubmissions, menuCode: 'campaign:submission',
  },
] as const

const CONFIG_NAVIGATION = [
  {
    name: 'dcc-config', path: 'config/dcc', label: '全局 DCC', icon: SlidersHorizontal,
    permission: CONFIG_PERMISSIONS.dccList, menuCode: 'config:dcc',
  },
] as const

export const NAVIGATION_GROUPS = [
  { label: '工作台', items: WORKBENCH_NAVIGATION },
  { label: '商城接入', items: ONBOARDING_NAVIGATION },
  { label: '活动运营', items: CAMPAIGN_NAVIGATION },
  { label: '参数配置', items: CONFIG_NAVIGATION },
  { label: '系统管理', items: SYSTEM_NAVIGATION },
] as const

type NavigationItem = typeof NAVIGATION_GROUPS[number]['items'][number]

export const ALL_NAVIGATION = NAVIGATION_GROUPS.flatMap(({ label, items }) =>
  Array.from<NavigationItem>(items).map(item => ({ ...item, section: label })),
)

export function canAccessNavigation(
  item: { permission: string; alternatePermission?: string }, hasPermission: (code: string) => boolean,
) {
  return hasPermission(item.permission) || (item.alternatePermission !== undefined && hasPermission(item.alternatePermission))
}
