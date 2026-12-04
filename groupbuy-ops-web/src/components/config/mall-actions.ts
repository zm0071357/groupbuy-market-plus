import type { MallConfig } from '../../api/ops'

export type MallAction =
  | { kind: 'register' }
  | { kind: 'edit' | 'enabled' | 'rotate'; mall: MallConfig }
