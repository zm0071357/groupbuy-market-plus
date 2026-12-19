import { onUnmounted, ref, shallowRef } from 'vue'
import type { CursorPage } from '../../api/developer-malls'
import { MerchantApiError } from '../../api/merchant'
import { OpsApiError } from '../../api/ops'

export function developerMallError(failure: unknown, fallback: string) {
  return failure instanceof MerchantApiError || failure instanceof OpsApiError ? failure.message : fallback
}

export function useCursorPage<T>(fetchPage: (after: string, signal: AbortSignal) => Promise<CursorPage<T>>) {
  const rows = shallowRef<T[]>([])
  const after = ref<string | null>(null)
  const loading = ref(false)
  const error = ref('')
  let request: AbortController | undefined

  async function load(append = false) {
    const cursor = append ? after.value : '0'
    if (!cursor || (append && loading.value)) return
    request?.abort()
    const current = new AbortController()
    request = current
    loading.value = true
    error.value = ''
    if (!append) {
      rows.value = []
      after.value = null
    }
    try {
      const page = await fetchPage(cursor, current.signal)
      if (current.signal.aborted) return
      if (!Array.isArray(page?.items) || (page.nextAfter !== null
        && (typeof page.nextAfter !== 'string' || !page.nextAfter || page.nextAfter === cursor))) {
        error.value = '列表数据异常，请刷新重试。'
        return
      }
      rows.value = append ? [...rows.value, ...page.items] : page.items
      after.value = page.nextAfter
    } catch (failure) {
      if (!current.signal.aborted) error.value = developerMallError(failure, '列表加载失败，请重试。')
    } finally {
      if (request === current) loading.value = false
    }
  }

  onUnmounted(() => request?.abort())
  return { rows, after, loading, error, load }
}
