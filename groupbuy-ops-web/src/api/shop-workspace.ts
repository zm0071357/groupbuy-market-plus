export interface ShopWorkspaceSession {
  workspaceToken: string
  merchantId: string
  mallId: string
  mallName: string
  shopName: string
  permission: 'VIEW' | 'MANAGE'
  shopEligibility: 'ACTIVE' | 'SUSPENDED'
}

export interface WorkspacePage<T> {
  items: T[]
  page: number
  size: number
  hasMore: boolean
}

export interface ShopActivity {
  activityId: string
  activityName: string
  goodsNames: string[]
  status: string
  startTime?: string | null
  endTime?: string | null
}

export interface TeamStatistics {
  totalTeams: number
  completedTeams: number
  virtualCompletedTeams: number
}

export interface ShopTeam {
  teamId: string
  status: string
  targetCount: number
  completeCount: number
  virtualCompleted: boolean
  virtualCompletedCount: number
}

export interface ShopActivityDetail extends ShopActivity {
  teams: WorkspacePage<ShopTeam>
  teamStatistics?: TeamStatistics
}

export interface ShopTeamDetail extends ShopTeam {
  orders: WorkspacePage<{ outTradeNo: string; status: string }>
}

export class ShopWorkspaceError extends Error {
  constructor(readonly status: number, readonly code: string, readonly info?: string) {
    super(code)
  }
}

const storageKey = 'groupbuy.shop-workspace.session'
const base = '/workspace/api/v1'

function isWorkspaceSession(value: unknown): value is ShopWorkspaceSession {
  return typeof value === 'object' && value !== null
    && 'workspaceToken' in value && typeof value.workspaceToken === 'string' && Boolean(value.workspaceToken)
    && 'merchantId' in value && typeof value.merchantId === 'string'
    && 'mallId' in value && typeof value.mallId === 'string'
    && 'mallName' in value && typeof value.mallName === 'string'
    && 'shopName' in value && typeof value.shopName === 'string'
    && 'permission' in value && (value.permission === 'VIEW' || value.permission === 'MANAGE')
    && 'shopEligibility' in value && (value.shopEligibility === 'ACTIVE' || value.shopEligibility === 'SUSPENDED')
}

export function restoreWorkspaceSession(): ShopWorkspaceSession | null {
  try {
    const value: unknown = JSON.parse(sessionStorage.getItem(storageKey) ?? 'null')
    return isWorkspaceSession(value) ? value : null
  } catch {
    return null
  }
}

export function storeWorkspaceSession(session: ShopWorkspaceSession | null) {
  try {
    if (session) sessionStorage.setItem(storageKey, JSON.stringify(session))
    else sessionStorage.removeItem(storageKey)
  } catch {
    // 浏览器禁用存储时，当次页面会话仍可使用。
  }
}

export interface WorkspaceRequest {
  signal: AbortSignal
  token?: string
  launchCode?: string
  interactive?: boolean
  method?: 'POST' | 'PUT'
  body?: unknown
}

export async function requestShopWorkspace<T>(path: string, options: WorkspaceRequest): Promise<T> {
  const headers = new Headers({ Accept: 'application/json' })
  if (options.token) headers.set('Authorization', 'Bearer ' + options.token)
  if (options.interactive) headers.set('X-Workspace-Activity', 'interactive')
  const body = options.launchCode === undefined ? options.body : { launchCode: options.launchCode }
  if (body !== undefined) headers.set('Content-Type', 'application/json')

  let response: Response
  try {
    response = await fetch(base + path, {
      method: options.method ?? (options.launchCode === undefined ? 'GET' : 'POST'),
      body: body === undefined ? undefined : JSON.stringify(body),
      headers,
      signal: AbortSignal.any([options.signal, AbortSignal.timeout(15_000)]),
      cache: 'no-store',
      redirect: 'error',
      credentials: 'omit',
    })
  } catch (failure) {
    if (options.signal.aborted) throw failure
    throw new ShopWorkspaceError(0, 'NETWORK_ERROR')
  }

  const payload: unknown = await response.json().catch(() => null)
  if (typeof payload !== 'object' || payload === null || !('code' in payload) || typeof payload.code !== 'string') {
    throw new ShopWorkspaceError(response.status, 'INVALID_RESPONSE')
  }
  if (!response.ok || payload.code !== '0000') {
    const info = 'info' in payload && typeof payload.info === 'string' ? payload.info : undefined
    throw new ShopWorkspaceError(response.status, payload.code, info)
  }
  if (!('data' in payload) || payload.data === null || payload.data === undefined) {
    throw new ShopWorkspaceError(response.status, 'INVALID_RESPONSE')
  }
  return payload.data as T
}

function pageQuery(page: number) {
  return '?' + new URLSearchParams({ page: String(page), size: '20' })
}

const activities = '/shop/activities'
const activityPath = (id: string) => activities + '/' + encodeURIComponent(id)

export const shopWorkspaceApi = {
  async exchange(launchCode: string, signal: AbortSignal) {
    const session = await requestShopWorkspace<unknown>('/shop-sso/exchanges', { launchCode, signal })
    if (!isWorkspaceSession(session)) throw new ShopWorkspaceError(200, 'INVALID_RESPONSE')
    return session
  },
  activities(page: number, options: WorkspaceRequest) {
    return requestShopWorkspace<WorkspacePage<ShopActivity>>(activities + pageQuery(page), options)
  },
  activity(activityId: string, page: number, options: WorkspaceRequest) {
    return requestShopWorkspace<ShopActivityDetail>(activityPath(activityId) + pageQuery(page), options)
  },
  team(activityId: string, teamId: string, page: number, options: WorkspaceRequest) {
    return requestShopWorkspace<ShopTeamDetail>(activityPath(activityId) + '/teams/' + encodeURIComponent(teamId) + pageQuery(page), options)
  },
}
