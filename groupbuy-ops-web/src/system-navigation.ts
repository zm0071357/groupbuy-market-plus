import { KeyRound, ListTree, Shield, SlidersHorizontal, Store, Users } from 'lucide-vue-next'
import { CONFIG_PERMISSIONS, USER_PERMISSIONS } from './api/ops'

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

const CONFIG_NAVIGATION = [
  {
    name: 'mall-config', path: 'config/malls', label: '商城接入配置', icon: Store,
    permission: CONFIG_PERMISSIONS.mallList, menuCode: 'config:mall',
  },
  {
    name: 'dcc-config', path: 'config/dcc', label: '全局 DCC', icon: SlidersHorizontal,
    permission: CONFIG_PERMISSIONS.dccList, menuCode: 'config:dcc',
  },
] as const

export const NAVIGATION_GROUPS = [
  { label: '系统管理', items: SYSTEM_NAVIGATION },
  { label: '参数配置', items: CONFIG_NAVIGATION },
] as const

export const ALL_NAVIGATION = [
  ...SYSTEM_NAVIGATION.map(item => ({ ...item, section: '系统管理' })),
  ...CONFIG_NAVIGATION.map(item => ({ ...item, section: '参数配置' })),
]
