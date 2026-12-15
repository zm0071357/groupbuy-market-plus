import { onUnmounted, ref, shallowRef } from 'vue'
import { errorMessage } from '../../api/merchant'

const PAGE_SIZE = 20

export function useCampaignList<T extends { id: string }>(
  fetchRows: (afterId: string, limit: number, signal: AbortSignal) => Promise<T[]>,
) {
  const rows = shallowRef<T[]>([])
  const loading = ref(false)
  const error = ref('')
  const cursors = ref(['0'])
  const hasNext = ref(false)
  let request: AbortController | undefined

  function clear() {
    request?.abort()
    request = undefined
    rows.value = []
    error.value = ''
    loading.value = false
    cursors.value = ['0']
    hasNext.value = false
  }

  async function load(history = cursors.value) {
    request?.abort()
    const current = new AbortController()
    request = current
    loading.value = true
    error.value = ''
    try {
      const result = await fetchRows(history.at(-1) ?? '0', PAGE_SIZE + 1, current.signal)
      if (current.signal.aborted) return
      rows.value = result.slice(0, PAGE_SIZE)
      cursors.value = history
      hasNext.value = result.length > PAGE_SIZE
    } catch (failure) {
      if (current.signal.aborted) return
      rows.value = []
      error.value = errorMessage(failure, '列表加载失败，请重试。')
      hasNext.value = false
    } finally {
      if (request === current) loading.value = false
    }
  }

  function previous() {
    if (cursors.value.length > 1 && !loading.value) void load(cursors.value.slice(0, -1))
  }

  function next() {
    const last = rows.value.at(-1)
    if (last && hasNext.value && !loading.value) void load([...cursors.value, last.id])
  }

  onUnmounted(() => request?.abort())
  return { rows, loading, error, cursors, hasNext, load, clear, previous, next }
}
