<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { RefreshCw } from 'lucide-vue-next'
import { opsApi, type WorkbenchCounts } from '../api/ops'
import { useSessionStore } from '../stores/session'
import Button from '../components/ui/Button.vue'
import PlatformQueue from '../components/workbenches/PlatformQueue.vue'
import { workflowError } from '../components/workflows/useWorkflowList'
import '../components/workflows/workflows.css'

const session = useSessionStore()
const counts = ref<WorkbenchCounts>()
const now = ref(Date.now())
const revision = ref(0)
const loading = ref(true)
const error = ref('')
let request: AbortController | undefined
let interval: ReturnType<typeof setInterval> | undefined

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const result = await opsApi.getWorkbench(current.signal)
    if (!current.signal.aborted) {
      counts.value = result
      now.value = Date.now()
      revision.value += 1
    }
  } catch (failure) {
    if (!current.signal.aborted) error.value = workflowError(failure, '待办加载失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

onMounted(() => {
  void load()
  interval = setInterval(() => { now.value = Date.now() }, 60000)
})
onUnmounted(() => {
  if (interval) clearInterval(interval)
  request?.abort()
})
</script>

<template>
  <section class="workflow-view" aria-labelledby="dashboard-title">
    <header class="workflow-heading">
      <h1 id="dashboard-title">团一团运营工作台</h1>
      <Button variant="secondary" :disabled="loading" @click="load">
        <RefreshCw :size="15" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <p v-if="loading && !counts" class="workflow-state" role="status">正在加载商城入驻待办…</p>
    <div v-if="error" class="workflow-state" role="alert">
      <p class="form-error">{{ error }}</p>
      <Button variant="secondary" @click="load">重试</Button>
    </div>
    <template v-if="counts">
      <PlatformQueue :owner="session.operator?.id" status="PENDING_REVIEW" :now="now" :total="counts.pendingReview" :revision="revision" />
      <PlatformQueue v-if="counts.pendingActivation > 0" :owner="session.operator?.id" status="PENDING_ACTIVATION" :now="now" :total="counts.pendingActivation" :revision="revision" />
    </template>
  </section>
</template>
