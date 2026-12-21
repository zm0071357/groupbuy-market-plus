<script lang="ts">
const remembered = new Map<string, { loaded: number; top: number }>()
</script>

<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { ChevronRight } from 'lucide-vue-next'
import { opsApi, type WorkbenchQueueItem, type WorkbenchQueueStatus } from '../../api/ops'
import Button from '../ui/Button.vue'
import { workflowError } from '../workflows/useWorkflowList'
import { formatWorkflowTime } from '../workflows/workflowDisplay'
import './workbenches.css'

const props = defineProps<{
  owner: number | undefined
  status: WorkbenchQueueStatus
  total: number
  revision: number
  now: number
}>()
const rows = ref<WorkbenchQueueItem[]>([])
const after = ref<string | null>(null)
const loading = ref(false)
const error = ref('')
const region = ref<HTMLDivElement>()
const sentinel = ref<HTMLDivElement>()
const key = `${props.owner ?? ''}:${props.status}`
const label = props.status === 'PENDING_REVIEW' ? '待审核申请' : '待确认登记'
let controller: AbortController | undefined
let observer: IntersectionObserver | undefined
let failedPage: 'first' | 'more' | undefined

function waiting(queuedAt: string) {
  const timestamp = Date.parse(queuedAt)
  if (!Number.isFinite(timestamp)) return '—'
  const minutes = Math.max(0, Math.floor((props.now - timestamp) / 60000))
  if (minutes < 1) return '不足 1 分钟'
  if (minutes < 60) return `${minutes} 分钟`
  const days = Math.floor(minutes / 1440)
  const hours = Math.floor((minutes % 1440) / 60)
  if (days) return hours ? `${days} 天 ${hours} 小时` : `${days} 天`
  return `${hours} 小时`
}

async function fetchPage(cursor: string | null, signal: AbortSignal) {
  const page = await opsApi.getWorkbenchQueue(props.status, cursor, signal)
  if (signal.aborted) return
  const loaded = new Set(rows.value.map(item => item.id))
  rows.value.push(...page.items.filter(item => !loaded.has(item.id)))
  after.value = page.nextAfterId === cursor ? null : page.nextAfterId
}

function remember() {
  if (!region.value || !rows.value.length) return
  remembered.set(key, { loaded: rows.value.length, top: region.value.scrollTop })
}

async function load(initial: boolean) {
  if (!initial && (loading.value || !after.value)) return
  controller?.abort()
  const current = new AbortController()
  controller = current
  loading.value = true
  error.value = ''
  let top = 0
  try {
    if (initial) {
      const previous = remembered.get(key)
      top = previous?.top ?? 0
      rows.value = []
      after.value = null
      await fetchPage(null, current.signal)
      while (!current.signal.aborted && after.value && rows.value.length < (previous?.loaded ?? 0)) {
        await fetchPage(after.value, current.signal)
      }
      await nextTick()
      if (!current.signal.aborted && region.value) region.value.scrollTop = top
    } else {
      await fetchPage(after.value, current.signal)
    }
  } catch (failure) {
    if (!current.signal.aborted) {
      failedPage = initial ? 'first' : 'more'
      error.value = workflowError(failure, '暂时无法加载待办，请重试。')
    }
  } finally {
    if (controller === current) loading.value = false
  }
}

watch(sentinel, (element, previous) => {
  if (previous) observer?.unobserve(previous)
  if (element) observer?.observe(element)
})
watch(() => props.revision, () => {
  remember()
  void load(true)
})
onMounted(() => {
  if ('IntersectionObserver' in window) {
    observer = new IntersectionObserver(entries => {
      if (entries.some(entry => entry.isIntersecting) && !error.value) void load(false)
    }, { root: region.value, rootMargin: '80px' })
    if (sentinel.value) observer.observe(sentinel.value)
  }
  void load(true)
})
onUnmounted(() => {
  remember()
  observer?.disconnect()
  controller?.abort()
})
</script>

<template>
  <section class="wb-panel platform-queue" :aria-label="label" :aria-busy="loading">
    <header class="wb-panel-heading">
      <h2>{{ label }}</h2>
      <span class="wb-count">{{ total }} 条</span>
    </header>
    <div ref="region" class="platform-queue-scroll" tabindex="0" :aria-label="label + '列表'" @scroll.passive="remember">
      <table v-if="rows.length" class="wb-table">
        <caption class="sr-only">{{ label }}</caption>
        <thead><tr><th scope="col">商城名称</th><th scope="col">申请人</th><th scope="col">{{ status === 'PENDING_REVIEW' ? '提交时间' : '进入待确认时间' }}</th><th scope="col">已等待</th></tr></thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <th scope="row">
              <RouterLink class="wb-link" :to="{ name: 'applications', query: { status, applicationId: row.id, workbench: '1' } }" @click="remember">
                {{ row.name }} <ChevronRight :size="14" aria-hidden="true" />
              </RouterLink>
            </th>
            <td><span class="wb-mobile-label">申请人</span>{{ row.applicantName || '—' }}</td>
            <td><span class="wb-mobile-label">时间</span><time :datetime="row.queuedAt">{{ formatWorkflowTime(row.queuedAt) }}</time></td>
            <td><span class="wb-mobile-label">已等待</span>{{ waiting(row.queuedAt) }}</td>
          </tr>
        </tbody>
      </table>
      <p v-if="loading" class="wb-state" role="status">正在加载申请…</p>
      <div v-else-if="error" class="wb-state" role="alert">
        <p>{{ error }}</p>
        <Button variant="secondary" @click="load(failedPage === 'first')">重试</Button>
      </div>
      <p v-else-if="!rows.length" class="wb-state">当前没有{{ label }}</p>
      <div v-else-if="after" ref="sentinel" class="wb-state">
        <Button variant="secondary" @click="load(false)">加载更多</Button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.platform-queue-scroll { max-height: min(58vh, 35rem); overflow: auto; overscroll-behavior: contain; scrollbar-gutter: stable; }
.platform-queue-scroll:focus-visible { outline-offset: -2px; }
.platform-queue :deep(thead th) { position: sticky; top: 0; background: var(--sheet); }
.platform-queue :deep(.wb-table td:last-child) { font-variant-numeric: tabular-nums; }
</style>
