<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ChevronRight, RefreshCw } from 'lucide-vue-next'
import { opsApi, type DashboardCounts } from '../api/ops'
import Button from '../components/ui/Button.vue'
import { workflowError } from '../components/workflows/useWorkflowList'
import '../components/workflows/workflows.css'

const counts = ref<DashboardCounts | null>(null)
const loading = ref(true)
const error = ref('')
const cards = computed(() => {
  if (!counts.value) return []
  return [
    { label: '待审核入驻', count: counts.value.pendingApplications, target: 'applications', status: 'PENDING_REVIEW' },
    { label: '待确认登记', count: counts.value.pendingOpening, target: 'applications', status: 'PENDING_ACTIVATION' },
    { label: '待审核商品', count: counts.value.pendingSubmissions, target: 'submissions', status: 'PENDING' },
  ].filter(item => item.count !== null)
})
let request: AbortController | undefined

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const result = await opsApi.getDashboard(current.signal)
    if (!current.signal.aborted) counts.value = result
  } catch (failure) {
    if (!current.signal.aborted) {
      counts.value = null
      error.value = workflowError(failure, '待办加载失败，请重试。')
    }
  } finally {
    if (request === current) loading.value = false
  }
}

onMounted(load)
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="workflow-view" aria-labelledby="dashboard-title">
    <header class="workflow-heading">
      <h1 id="dashboard-title">运营概览</h1>
      <Button variant="secondary" :disabled="loading" @click="load">
        <RefreshCw :size="15" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <section class="workflow-panel" aria-label="运营待办" :aria-busy="loading">
      <p v-if="loading" class="workflow-state" role="status">正在加载待办</p>
      <div v-else-if="error" class="workflow-state">
        <p class="form-error" role="alert">{{ error }}</p>
        <Button variant="secondary" @click="load">重试</Button>
      </div>
      <p v-else-if="!cards.length" class="workflow-state">当前账号没有可查看的待办</p>
      <ul v-else class="dashboard-queue">
        <li v-for="card in cards" :key="card.status">
          <RouterLink :to="{ name: card.target, query: { status: card.status } }">
            <span>{{ card.label }}</span>
            <strong>{{ card.count }}</strong>
            <ChevronRight :size="16" aria-hidden="true" />
          </RouterLink>
        </li>
      </ul>
    </section>
  </section>
</template>

<style scoped>
.dashboard-queue { margin: 0; padding: 0; list-style: none; }
.dashboard-queue li + li { border-top: 1px solid var(--rule); }
.dashboard-queue a { display: grid; grid-template-columns: minmax(0, 1fr) auto auto; gap: .875rem; align-items: center; padding: 1rem; font-weight: 600; }
.dashboard-queue a:hover { background: var(--muted); }
.dashboard-queue a:focus-visible { outline-offset: -3px; }
.dashboard-queue strong { font-size: 1.25rem; font-variant-numeric: tabular-nums; color: var(--primary); }
</style>
