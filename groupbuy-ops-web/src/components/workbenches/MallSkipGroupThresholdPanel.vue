<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { isSkipGroupThreshold, maxSkipGroupThreshold, operationsWorkbench, type MallSkipGroupRule } from '../../api/operations-workbench'
import Button from '../ui/Button.vue'
import { isScopeExpired, operationsError } from './operations-display'

const props = defineProps<{ token: string }>()
const emit = defineEmits<{ sessionFailure: [failure: unknown] }>()
const saved = ref<MallSkipGroupRule>()
const enabled = ref(false)
const requiredOrders = ref<number | ''>('')
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const invalid = ref(false)
const success = ref(false)
let request: AbortController | undefined

const dirty = computed(() => enabled.value !== saved.value?.enabled
  || (enabled.value && requiredOrders.value !== saved.value?.requiredOrders))

function resetFeedback() {
  error.value = ''
  invalid.value = false
  success.value = false
}

function assign(rule: MallSkipGroupRule) {
  saved.value = rule
  enabled.value = rule.enabled
  requiredOrders.value = rule.requiredOrders
}

function changeEnabled(event: Event) {
  enabled.value = (event.target as HTMLInputElement).checked
  if (!enabled.value && saved.value) requiredOrders.value = saved.value.requiredOrders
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
    const rule = await operationsWorkbench.getSkipGroupThreshold({
      token: props.token, signal: current.signal, interactive,
    })
    if (current.signal.aborted) return
    assign(rule)
  } catch (failure) {
    if (!current.signal.aborted) handleFailure(failure, '加载免拼设置失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

async function save() {
  const previous = saved.value
  if (!previous || saving.value || !dirty.value) return
  const threshold = enabled.value ? requiredOrders.value : previous.requiredOrders
  resetFeedback()
  if (!isSkipGroupThreshold(threshold)) {
    invalid.value = true
    error.value = '请填写有效的正整数，上限为 2147483647。'
    return
  }

  const current = new AbortController()
  request = current
  saving.value = true
  try {
    const rule = await operationsWorkbench.saveSkipGroupThreshold({ enabled: enabled.value, requiredOrders: threshold }, {
      token: props.token, signal: current.signal, interactive: true,
    })
    if (current.signal.aborted) return
    assign(rule)
    success.value = true
  } catch (failure) {
    if (current.signal.aborted) return
    handleFailure(failure, '保存免拼设置失败，请重试。')
  } finally {
    if (request === current) saving.value = false
  }
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="wb-panel" aria-labelledby="mall-skip-group-threshold-title" :aria-busy="loading || saving">
    <header class="wb-panel-heading">
      <h2 id="mall-skip-group-threshold-title">免拼设置</h2>
    </header>
    <div class="skip-rule-body">
      <p v-if="loading" class="wb-muted" role="status">正在加载免拼设置…</p>
      <div v-else-if="saved === undefined" class="skip-rule-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load(true)">重试</Button></div>
      </div>
      <form v-else class="skip-rule-form" novalidate @submit.prevent="save" @input="resetFeedback">
        <label class="field-label skip-rule-toggle">
          <input class="skip-rule-switch" type="checkbox" role="switch" :checked="enabled"
            :disabled="saving"
            @change="changeEnabled" />
          开放商城免拼
        </label>
        <p id="mall-skip-group-threshold-note" class="wb-muted">
          日常拼团和大促共用门槛，默认每 2 笔结算完成订单获得一次机会。修改门槛后按新值重新计算。普通团仅团长一人锁单且已付款时，可在有效期内按原订单实付价免拼成团。
        </p>
        <label class="field-label skip-rule-field">兑换一次机会所需订单数（笔）
          <input
            v-model.number="requiredOrders" class="field-input" type="number" inputmode="numeric"
            required min="1" :max="maxSkipGroupThreshold" step="1" :disabled="saving || !enabled"
            :aria-invalid="invalid || undefined"
            :aria-describedby="invalid ? 'mall-skip-group-threshold-error' : 'mall-skip-group-threshold-note'"
          />
        </label>
        <p v-if="error" id="mall-skip-group-threshold-error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="success" class="skip-rule-feedback" role="status">免拼设置已保存。</p>
        <div class="wb-controls">
          <Button type="submit" :disabled="saving || !dirty">
            {{ saving ? '正在保存…' : '保存免拼设置' }}
          </Button>
        </div>
      </form>
    </div>
  </section>
</template>

<style scoped>
.skip-rule-body { display: grid; gap: 1rem; padding: 1rem; }
.skip-rule-form { display: grid; gap: .85rem; }
.skip-rule-body p { margin: 0; }
.skip-rule-toggle { display: flex; align-items: center; gap: .65rem; width: fit-content; min-height: 2.25rem; }
.skip-rule-switch {
  appearance: none;
  display: inline-grid;
  align-items: center;
  box-sizing: border-box;
  width: 2.35rem;
  height: 1.3rem;
  margin: 0;
  padding-inline: .17rem;
  border: 1px solid var(--muted-foreground);
  border-radius: 1rem;
  cursor: pointer;
}
.skip-rule-switch::before {
  content: '';
  width: .84rem;
  aspect-ratio: 1;
  border-radius: 50%;
  background: var(--muted-foreground);
}
.skip-rule-switch:checked { background: var(--primary); border-color: var(--primary); }
.skip-rule-switch:checked::before { justify-self: end; background: var(--primary-foreground); }
.skip-rule-switch:focus-visible { outline: 2px solid var(--primary); outline-offset: 2px; }
.skip-rule-switch:disabled { cursor: default; opacity: .55; }
.skip-rule-field { display: grid; gap: .375rem; width: min(100%, 15.6rem); font-size: .88rem; }
.skip-rule-field .field-input { width: 100%; }
.skip-rule-feedback { color: var(--positive); }
@media (max-width: 620px) {
  .skip-rule-toggle { min-height: 2.75rem; }
}
@media (forced-colors: active) {
  .skip-rule-switch { appearance: auto; width: 1rem; height: 1rem; }
  .skip-rule-switch::before { content: none; }
}
</style>
