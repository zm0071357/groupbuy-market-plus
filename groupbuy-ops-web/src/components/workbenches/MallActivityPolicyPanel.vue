<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { STRATEGY_LABELS, type Strategy } from '../../api/campaign'
import { mallActivityPlayTypes, operationsWorkbench, type MallActivityPolicy } from '../../api/operations-workbench'
import { dailyPlayLabels } from '../../api/shop-daily'
import Button from '../ui/Button.vue'
import { isScopeExpired, operationsError } from './operations-display'

const props = defineProps<{ token: string }>()
const emit = defineEmits<{ sessionFailure: [failure: unknown] }>()
const strategies = Object.keys(STRATEGY_LABELS) as Strategy[]
const saved = ref<MallActivityPolicy>()
const enabledPlayTypes = ref<MallActivityPolicy['enabledPlayTypes']>([])
const enabledDiscountStrategies = ref<Strategy[]>([])
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref(false)
let request: AbortController | undefined

const dirty = computed(() => {
  const current = saved.value
  return current && (
    mallActivityPlayTypes.some(play => current.enabledPlayTypes.includes(play) !== enabledPlayTypes.value.includes(play))
    || strategies.some(strategy => current.enabledDiscountStrategies.includes(strategy) !== enabledDiscountStrategies.value.includes(strategy))
  )
})

function resetFeedback() {
  error.value = ''
  success.value = false
}

function assign(policy: MallActivityPolicy) {
  saved.value = policy
  enabledPlayTypes.value = [...policy.enabledPlayTypes]
  enabledDiscountStrategies.value = [...policy.enabledDiscountStrategies]
}

function handleFailure(failure: unknown, fallback: string) {
  if (isScopeExpired(failure)) emit('sessionFailure', failure)
  else error.value = operationsError(failure, fallback)
}

async function load(interactive = false) {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  resetFeedback()
  try {
    const policy = await operationsWorkbench.getMallActivityPolicy({
      token: props.token, signal: current.signal, interactive,
    })
    if (current.signal.aborted) return
    assign(policy)
  } catch (failure) {
    if (!current.signal.aborted) handleFailure(failure, '加载活动规则失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

async function save() {
  if (loading.value || saving.value || !dirty.value) return
  resetFeedback()
  const current = new AbortController()
  request = current
  saving.value = true
  try {
    const policy = await operationsWorkbench.saveMallActivityPolicy({
      enabledPlayTypes: mallActivityPlayTypes.filter(play => enabledPlayTypes.value.includes(play)),
      enabledDiscountStrategies: strategies.filter(strategy => enabledDiscountStrategies.value.includes(strategy)),
    }, { token: props.token, signal: current.signal, interactive: true })
    if (current.signal.aborted) return
    assign(policy)
    success.value = true
  } catch (failure) {
    if (current.signal.aborted) return
    handleFailure(failure, '保存活动规则失败，请重试。')
  } finally {
    if (request === current) saving.value = false
  }
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="wb-panel" aria-labelledby="mall-activity-policy-title" :aria-busy="loading || saving">
    <header class="wb-panel-heading"><h2 id="mall-activity-policy-title">活动规则</h2></header>
    <div class="activity-policy-body">
      <p v-if="loading" class="wb-muted" role="status">正在加载活动规则…</p>
      <div v-else-if="!saved" class="activity-policy-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load(true)">重试</Button></div>
      </div>
      <form v-else class="activity-policy-form" @submit.prevent="save" @change="resetFeedback">
        <p class="wb-muted">商城和旗下店铺按这些规则配置日常拼团与大促。已发布排期和已获批方案继续执行。</p>
        <div class="activity-policy-groups">
          <fieldset :disabled="saving" class="activity-policy-group">
            <legend class="field-label">拼团玩法</legend>
            <label v-for="play in mallActivityPlayTypes" :key="play" class="activity-policy-choice">
              <input v-model="enabledPlayTypes" type="checkbox" :value="play" />
              <span>{{ dailyPlayLabels[play] }}</span>
            </label>
          </fieldset>
          <fieldset :disabled="saving" class="activity-policy-group">
            <legend class="field-label">优惠方式</legend>
            <label v-for="strategy in strategies" :key="strategy" class="activity-policy-choice">
              <input v-model="enabledDiscountStrategies" type="checkbox" :value="strategy" />
              <span>{{ STRATEGY_LABELS[strategy] }}</span>
            </label>
          </fieldset>
        </div>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="success" class="activity-policy-feedback" role="status">活动规则已保存。</p>
        <div class="wb-controls">
          <Button type="submit" :disabled="saving || !dirty">{{ saving ? '正在保存…' : '保存活动规则' }}</Button>
        </div>
      </form>
    </div>
  </section>
</template>

<style scoped>
.activity-policy-body { padding: 1rem; }
.activity-policy-form { display: grid; gap: .85rem; }
.activity-policy-body p { margin: 0; }
.activity-policy-groups { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 16rem), 1fr)); gap: .75rem 1.5rem; max-width: 47rem; }
.activity-policy-group { display: flex; flex-wrap: wrap; align-content: start; gap: .12rem .85rem; min-width: 0; border: 0; padding: 0; }
.activity-policy-group legend { margin-bottom: .25rem; }
.activity-policy-choice { display: inline-flex; align-items: center; min-height: 2.25rem; gap: .4rem; }
.activity-policy-choice input { width: 1rem; height: 1rem; flex: 0 0 auto; accent-color: var(--primary); }
.activity-policy-feedback { color: var(--positive); }
@media (max-width: 620px) {
  .activity-policy-choice { min-height: 2.75rem; }
}
</style>
