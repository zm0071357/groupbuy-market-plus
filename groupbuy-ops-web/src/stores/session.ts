import { campaignApi, type CampaignAccess } from '../api/campaign'
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { MerchantApiError, merchantApi, setMerchantToken, type MerchantUser } from '../api/merchant'
import { OpsApiError, opsApi, platformApi, setApiSession, type AccountType, type CurrentUser, type PlatformActivationChallenge } from '../api/ops'

import { isInternalPlatform } from '../platform'

const STORAGE_KEY = isInternalPlatform ? 'groupbuy-ops.internal.session' : 'groupbuy-platform.session'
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
        && (session.accountType === 'OPERATOR' || (!isInternalPlatform && session.accountType === 'MERCHANT'))) {
        return session
      }
    }

    if (isInternalPlatform) return null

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
    if (!isInternalPlatform) {
      sessionStorage.removeItem(LEGACY_OPERATOR_KEY)
      sessionStorage.removeItem(LEGACY_MERCHANT_KEY)
    }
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
  const campaignAccess = ref<CampaignAccess[]>([])
  const shopAccessToken = ref<string | null>(null)
  const canConfirmShopAccess = computed(() => Boolean(shopAccessToken.value))
  const canApply = computed(() => merchant.value?.role === 'MALL_DEVELOPER'
    && merchant.value.landingPath === '/onboarding')

  let revision = 0
  let campaignAccessRequest: { revision: number; result: Promise<CampaignAccess[]> } | null = null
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
    shopAccessToken.value = null
    campaignAccess.value = []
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

    if (result.token === null) return result

    updateSession({ token: result.token, accountType: result.accountType }, null)
    if (result.accountType === 'MERCHANT') shopAccessToken.value = result.shopAccessToken ?? null
    return null
  }

  async function loginInternal(username: string, password: string) {
    updateSession(null, null)
    const requestedRevision = revision
    const result = await opsApi.loginInternal(username, password)
    if (revision !== requestedRevision) throw new DOMException('登录请求已失效', 'AbortError')
    updateSession({ token: result.token, accountType: 'OPERATOR' }, { ...result.user, accountType: 'OPERATOR' })
  }

  async function activate(challenge: PlatformActivationChallenge, password: string) {
    const requestedRevision = revision
    const result = await platformApi.activate(challenge.activationToken, password)
    if (revision !== requestedRevision) throw new DOMException('激活请求已失效', 'AbortError')
    updateSession({ token: result.token, accountType: 'MERCHANT' }, null)
    shopAccessToken.value = result.shopAccessToken ?? null
  }

  async function verifyShopAccess(code: string) {
    const current = merchant.value
    if (!current) throw new MerchantApiError('会话已失效，请重新登录。', 401, 'E2002')
    const requestedRevision = revision
    const result = await platformApi.loginByEmail(current.email.trim().toLowerCase(), code)
    if (revision !== requestedRevision) throw new DOMException('验证请求已失效', 'AbortError')
    if (result.token === null || result.accountType !== 'MERCHANT') {
      throw new MerchantApiError('账号状态已变化，请重新登录后查看商铺。', 403, 'SHOP_ACCESS_UNAVAILABLE')
    }
    updateSession({ token: result.token, accountType: 'MERCHANT' }, current)
    shopAccessToken.value = result.shopAccessToken ?? null
    return canConfirmShopAccess.value
  }

  async function acceptShop(shopAccountId: string) {
    const proof = shopAccessToken.value
    if (!proof) throw new MerchantApiError('请先验证邮箱，再确认商铺关联。', 403, 'E2015')
    try {
      return await merchantApi.acceptShop(shopAccountId, proof)
    } catch (failure) {
      if (failure instanceof MerchantApiError && failure.code === 'E2015' && shopAccessToken.value === proof) {
        shopAccessToken.value = null
      }
      throw failure
    }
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

  function refreshCampaignAccess(): Promise<CampaignAccess[]> {
    if (!merchant.value) return Promise.resolve([])
    const requestedRevision = revision
    if (campaignAccessRequest?.revision === requestedRevision) return campaignAccessRequest.result
    const result = campaignApi.access().then((grants) => {
      if (requestedRevision === revision) campaignAccess.value = grants
      return requestedRevision === revision ? grants : []
    }).finally(() => {
      if (campaignAccessRequest?.revision === requestedRevision) campaignAccessRequest = null
    })
    campaignAccessRequest = { revision: requestedRevision, result }
    return result
  }

  function hasPermission(code: string) {
    return operator.value?.permissionCodes.includes(code) ?? false
  }

  return {
    token, user, operator, merchant, expired, canApply, canConfirmShopAccess, restore, refresh,
    login, loginInternal, activate, verifyShopAccess, acceptShop, establishMerchant, logout, hasPermission,
    campaignAccess, refreshCampaignAccess,
  }
})
