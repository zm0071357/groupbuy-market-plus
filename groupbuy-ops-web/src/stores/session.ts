import { defineStore } from 'pinia'
import { ref } from 'vue'
import { OpsApiError, opsApi, setApiSession, type CurrentUser } from '../api/ops'

const STORAGE_KEY = 'groupbuy-ops.session'

function readToken(): string | null {
  try {
    return sessionStorage.getItem(STORAGE_KEY)
  } catch {
    return null
  }
}

function saveToken(token: string | null) {
  try {
    if (token) sessionStorage.setItem(STORAGE_KEY, token)
    else sessionStorage.removeItem(STORAGE_KEY)
  } catch {
    // 浏览器禁用存储时，当次页面会话仍可使用。
  }
}

export const useSessionStore = defineStore('session', () => {
  const token = ref<string | null>(readToken())
  const user = ref<CurrentUser | null>(null)
  const expired = ref(false)

  let revision = 0
  let restoring: { revision: number, result: Promise<CurrentUser | null> } | null = null

  function clearSession(wasExpired: boolean) {
    revision += 1
    token.value = null
    user.value = null
    expired.value = wasExpired
    saveToken(null)
    setApiSession(null, expireSession)
  }

  function expireSession() {
    clearSession(true)
  }

  setApiSession(token.value, expireSession)

  async function login(username: string, password: string): Promise<CurrentUser> {
    // 新登录独立于旧会话，晚到的旧请求不能使登录结果失效。
    clearSession(false)
    const requestedRevision = revision
    const result = await opsApi.login(username, password)
    if (revision !== requestedRevision) throw new DOMException('登录请求已失效', 'AbortError')

    token.value = result.token
    user.value = result.user
    expired.value = false
    saveToken(result.token)
    setApiSession(result.token, expireSession)
    return result.user
  }

  function refresh(): Promise<CurrentUser | null> {
    if (!token.value) return Promise.resolve(null)

    const requestedRevision = revision
    if (restoring?.revision === requestedRevision) return restoring.result

    const result = opsApi.me().then((current) => {
      if (revision === requestedRevision) user.value = current
      return user.value
    }).catch((error: unknown) => {
      if (revision !== requestedRevision) return user.value
      if (error instanceof OpsApiError && error.status === 401) {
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

  function restore(): Promise<CurrentUser | null> {
    return user.value ? Promise.resolve(user.value) : refresh()
  }

  async function logout(): Promise<void> {
    const request = token.value ? opsApi.logout() : Promise.resolve(null)
    clearSession(false)
    try {
      await request
    } catch (error) {
      if (!(error instanceof OpsApiError) || error.status !== 401) throw error
    }
  }

  function hasPermission(code: string) {
    return user.value?.permissionCodes.includes(code) ?? false
  }

  return { token, user, expired, restore, refresh, login, logout, hasPermission }
})
