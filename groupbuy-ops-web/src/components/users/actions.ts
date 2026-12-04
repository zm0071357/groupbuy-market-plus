import type { RoleCode, UserAccount } from '../../api/ops'

export type UserAction =
  | { kind: 'create' }
  | { kind: 'roles' | 'password' | 'enabled'; user: UserAccount }

export type UserChange =
  | { kind: 'create'; user: UserAccount }
  | { kind: 'roles'; user: UserAccount; roles: RoleCode[] }
  | { kind: 'password'; user: UserAccount }
  | { kind: 'enabled'; user: UserAccount; enabled: boolean }
