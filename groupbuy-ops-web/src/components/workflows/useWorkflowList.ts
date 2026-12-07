import { onUnmounted, ref, shallowRef } from 'vue'
import { OpsApiError } from '../../api/ops'

const PAGE_SIZE = 20

export function workflowError(failure: unknown, fallback: string) {
  return failure instanceof OpsApiError ? failure.message : fallback
}

export function useWorkflowList<T extends { id: number }>(
  fetchRows: (afterId: number, limit: number, signal: AbortSignal) => Promise<T[]>,
) {
  const rows = shallowRef<T[]>([])
  const cursors = ref([0])
  const loading = ref(true)
  const hasNext = ref(false)
  const error = ref('')
  let request: AbortController | undefined

  async function load(history = cursors.value) {
    request?.abort()
    const current = new AbortController()
    request = current
    loading.value = true
    error.value = ''
    try {
      const result = await fetchRows(history.at(-1) ?? 0, PAGE_SIZE + 1, current.signal)
      if (current.signal.aborted) return
      rows.value = result.slice(0, PAGE_SIZE)
      cursors.value = history
      hasNext.value = result.length > PAGE_SIZE
    } catch (failure) {
      if (current.signal.aborted) return
      rows.value = []
      cursors.value = history
      hasNext.value = false
      error.value = workflowError(failure, '列表加载失败，请重试。')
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
  return { rows, cursors, loading, hasNext, error, load, previous, next }
}
