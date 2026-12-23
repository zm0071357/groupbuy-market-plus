import { onUnmounted, ref, shallowRef } from 'vue'
import type { AudienceTag, AudienceTagPage } from '../api/audience-tags'

export function useAudienceTagPage(fetchPage: (keyword: string, cursor: string | null, signal: AbortSignal, interactive: boolean) => Promise<AudienceTagPage>, feedback: (failure: unknown) => string) {
  const keyword = ref('')
  const rows = shallowRef<AudienceTag[]>([])
  const cursor = ref<string | null>(null)
  const loading = ref(false)
  const error = ref('')
  let request: AbortController | undefined
  let searchedKeyword = ''

  async function load(append = false, interactive = true) {
    if (append && (!cursor.value || loading.value)) return
    if (!append) searchedKeyword = keyword.value.trim()
    const after = append ? cursor.value : null
    request?.abort()
    const current = new AbortController()
    request = current
    loading.value = true
    error.value = ''
    if (!append) {
      rows.value = []
      cursor.value = null
    }
    try {
      const result = await fetchPage(searchedKeyword, after, current.signal, interactive)
      if (current.signal.aborted) return
      if (!Array.isArray(result?.items) || (result.nextCursor !== null
          && (typeof result.nextCursor !== 'string' || !result.nextCursor || result.nextCursor === after))) {
        error.value = '标签列表数据异常，请重试。'
        return
      }
      rows.value = append ? [...rows.value, ...result.items] : result.items
      cursor.value = result.nextCursor
    } catch (failure) {
      if (!current.signal.aborted) error.value = feedback(failure)
    } finally {
      if (request === current) loading.value = false
    }
  }

  onUnmounted(() => request?.abort())
  return { keyword, rows, cursor, loading, error, load }
}
