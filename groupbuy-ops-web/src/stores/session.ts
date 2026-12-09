import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { MerchantApiError, merchantApi, setMerchantToken, type MerchantUser } from '../api/merchant'
import { OpsApiError, opsApi, platformApi, setApiSession, type AccountType, type CurrentUser } from '../api/ops'

const STORAGE_KEY = 'groupbuy-platform.session'
const LEGACY_OPERATOR_KEY = 'groupbuy-ops.session'
const LEGACY_MERCHANT_KEY = 'groupbuy-merchant.session'

interface StoredSession {
  token: string
  accountType: AccountType
}

type SessionUser = (CurrentUser & { accountType: 'OPERATOR' }) | (MerchantUser & { accountType: 'MERCHANT' })

function readSession(): StoredSession | null {
  try {
    const stored = sessionStorage.getItem(STORAGE_KEY)
    if (stored) {
      const session = JSON.parse(stored) as StoredSession | null
      if (session?.token && typeof session.token === 'string'
        && (session.accountType === 'OPERATOR' || session.accountType === 'MERCHANT')) {
        return session
      }
    }

    const operator = sessionStorage.getItem(LEGACY_OPERATOR_KEY)
    if (operator) return { token: operator, accountType: 'OPERATOR' }
    const merchant = sessionStorage.getItem(LEGACY_MERCHANT_KEY)
    return merchant ? { token: merchant, accountType: 'MERCHANT' } : null
  } catch {
    return null
  }
}

function saveSession(session: StoredSession | null) {
  try {
    if (session) sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session))
    else sessionStorage.removeItem(STORAGE_KEY)
    sessionStorage.removeItem(LEGACY_OPERATOR_KEY)
    sessionStorage.removeItem(LEGACY_MERCHANT_KEY)
  } catch {
    // 浏览器禁用存储时，当次页面会话仍可使用。
  }
}

function isUnauthorized(error: unknown) {
  return (error instanceof OpsApiError || error instanceof MerchantApiError) && error.status === 401
}

export const useSessionStore = defineStore('session', () => {
  const credentials = ref(readSession())
  const token = computed(() => credentials.value?.token ?? null)
  const user = ref<SessionUser | null>(null)
  const operator = computed(() => user.value?.accountType === 'OPERATOR' ? user.value : null)
  const merchant = computed(() => user.value?.accountType === 'MERCHANT' ? user.value : null)
  const expired = ref(false)
  const canApply = computed(() => merchant.value?.role === 'MALL_DEVELOPER'
    && merchant.value.landingPath === '/onboarding')

  let revision = 0
  let restoring: { revision: number, result: Promise<SessionUser | null> } | null = null

  function configureApi(session: StoredSession | null) {
    setApiSession(session?.accountType === 'OPERATOR' ? session.token : null, expireSession)
    setMerchantToken(session?.accountType === 'MERCHANT' ? session.token : null, expireSession)
  }

  function updateSession(session: StoredSession | null, currentUser: SessionUser | null, wasExpired = false) {
    revision += 1
    credentials.value = session
    user.value = currentUser
    expired.value = wasExpired
    saveSession(session)
    configureApi(session)
  }

  function expireSession() {
    updateSession(null, null, true)
  }

  configureApi(credentials.value)

  async function login(input: { username: string; password: string } | { email: string; code: string }) {
    // 新登录独立于旧会话，晚到的旧请求不能覆盖新会话。
    updateSession(null, null)
    const requestedRevision = revision
    const result = 'username' in input
      ? await platformApi.login(input.username, input.password)
      : await platformApi.loginByEmail(input.email, input.code)
    if (revision !== requestedRevision) throw new DOMException('登录请求已失效', 'AbortError')

    updateSession({ token: result.token, accountType: result.accountType }, null)
  }

  function establishMerchant(token: string, merchant: MerchantUser) {
    updateSession({ token, accountType: 'MERCHANT' }, { ...merchant, accountType: 'MERCHANT' })
  }

  async function loadUser(accountType: AccountType): Promise<SessionUser> {
    if (accountType === 'MERCHANT') return { ...await merchantApi.me(), accountType }
    return { ...await opsApi.me(), accountType }
  }

  function refresh(): Promise<SessionUser | null> {
    const active = credentials.value
    if (!active) return Promise.resolve(null)

    const requestedRevision = revision
    if (restoring?.revision === requestedRevision) return restoring.result

    const result = loadUser(active.accountType).then((current) => {
      if (revision === requestedRevision) {
        user.value = current
        saveSession(active)
      }
      return user.value
    }).catch((error: unknown) => {
      if (revision !== requestedRevision) return user.value
      if (isUnauthorized(error)) {
        expireSession()
        return null
      }
      throw error
    }).finally(() => {
      if (restoring?.revision === requestedRevision) restoring = null
    })
    restoring = { revision: requestedRevision, result }
    return result
  }

  function restore(): Promise<SessionUser | null> {
    return user.value ? Promise.resolve(user.value) : refresh()
  }

  async function logout(): Promise<void> {
    const type = credentials.value?.accountType
    const request = type === 'MERCHANT' ? merchantApi.logout()
      : type === 'OPERATOR' ? opsApi.logout() : Promise.resolve(null)
    updateSession(null, null)
    try {
      await request
    } catch (error) {
      if (!isUnauthorized(error)) throw error
    }
  }

  function hasPermission(code: string) {
    return operator.value?.permissionCodes.includes(code) ?? false
  }

  return { token, user, operator, merchant, expired, canApply, restore, refresh, login, establishMerchant, logout, hasPermission }
})
