import { shallowRef } from 'vue'
import { MerchantApiError, merchantApi, setMerchantToken, type MerchantUser } from './api'

const KEY = 'groupbuy-merchant.session'

function savedToken() {
  try { return sessionStorage.getItem(KEY) } catch { return null }
}

export const sessionToken = shallowRef(savedToken())
export const currentUser = shallowRef<MerchantUser | null>(null)
export const sessionExpired = shallowRef(false)
let restoring: Promise<void> | null = null

function updateSession(token: string | null, user: MerchantUser | null, expired = false) {
  sessionToken.value = token
  currentUser.value = user
  sessionExpired.value = expired
  setMerchantToken(token, expire)
  try {
    if (token) sessionStorage.setItem(KEY, token)
    else sessionStorage.removeItem(KEY)
  } catch {
    // 禁用浏览器存储时，在当前页面内保持会话。
  }
}

function expire() {
  updateSession(null, null, true)
}

setMerchantToken(sessionToken.value, expire)

export function establishSession(result: { token: string; user: MerchantUser }) {
  updateSession(result.token, result.user)
}

export function clearSession() {
  updateSession(null, null)
}

export function restoreSession() {
  const requestedToken = sessionToken.value
  if (!requestedToken || currentUser.value) return Promise.resolve()
  if (restoring) return restoring
  restoring = merchantApi.me().then(user => {
    if (requestedToken === sessionToken.value) currentUser.value = user
  }).catch((failure: unknown) => {
    if (requestedToken === sessionToken.value) throw failure
  }).finally(() => { restoring = null })
  return restoring
}

export async function signOut() {
  const request = sessionToken.value ? merchantApi.logout() : Promise.resolve(null)
  clearSession()
  try {
    await request
  } catch (failure) {
    if (!(failure instanceof MerchantApiError) || failure.status !== 401) throw failure
  }
}
