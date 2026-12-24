import { LayoutDashboard, ClipboardList, KeyRound, ListTree, Shield, ShieldAlert, SlidersHorizontal, Store, UserRoundCheck, Users } from 'lucide-vue-next'
import { isInternalPlatform } from './platform'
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

const MALL_NAVIGATION_ITEM = {
  name: 'malls', path: 'onboarding/malls', label: '已接入商城', icon: Store,
  permission: CONFIG_PERMISSIONS.mallList, menuCode: 'config:mall',
} as const

const ONBOARDING_NAVIGATION = [
  {
    name: 'workbench', path: 'workbench', label: '运营工作台', icon: LayoutDashboard,
    permission: WORKFLOW_PERMISSIONS.applications, menuCode: null,
  },
  {
    name: 'applications', path: 'onboarding/applications', label: '入驻申请', icon: ClipboardList,
    permission: WORKFLOW_PERMISSIONS.applications, menuCode: 'onboarding:application',
  },
  {
    name: 'mall-recovery', path: 'onboarding/mall-recovery', label: '交接申诉', icon: UserRoundCheck,
    permission: WORKFLOW_PERMISSIONS.reviewApplications, menuCode: null,
  },
  {
    name: 'shop-applications', path: 'onboarding/shop-applications', label: '商铺入驻', icon: Store,
    permission: WORKFLOW_PERMISSIONS.shopApplications, menuCode: 'onboarding:shop-application',
  },
  MALL_NAVIGATION_ITEM,
] as const

const CONFIG_NAVIGATION = [
  {
    name: 'dcc-config', path: 'config/dcc', label: '全局 DCC', icon: SlidersHorizontal,
    permission: CONFIG_PERMISSIONS.dccList, menuCode: 'config:dcc',
  },
] as const

const ACTIVITY_NAVIGATION = { label: '活动管理', items: [{
    name: 'activity-enforcement', path: 'activity-enforcement', label: '活动监管', icon: ShieldAlert,
    permission: CONFIG_PERMISSIONS.activityEnforcement, menuCode: null,
  }] } as const

const OPEN_NAVIGATION_GROUPS = [
  { label: '商城接入', items: ONBOARDING_NAVIGATION },
  ACTIVITY_NAVIGATION,
  { label: '系统管理', items: SYSTEM_NAVIGATION },
  { label: '参数配置', items: CONFIG_NAVIGATION },
] as const

const INTERNAL_NAVIGATION_GROUPS = [
  { label: '商城管理', items: [{ ...MALL_NAVIGATION_ITEM, label: '体系内商城' }] },
  ACTIVITY_NAVIGATION,
  { label: '系统管理', items: SYSTEM_NAVIGATION },
  { label: '参数配置', items: CONFIG_NAVIGATION },
] as const

export const NAVIGATION_GROUPS = isInternalPlatform ? INTERNAL_NAVIGATION_GROUPS : OPEN_NAVIGATION_GROUPS

type NavigationItem = typeof NAVIGATION_GROUPS[number]['items'][number]

export const ALL_NAVIGATION = NAVIGATION_GROUPS.flatMap(({ label, items }) =>
  Array.from<NavigationItem>(items).map(item => ({ ...item, section: label })),
)

export function canAccessNavigation(
  item: { permission: string }, hasPermission: (code: string) => boolean,
) {
  return hasPermission(item.permission)
}
