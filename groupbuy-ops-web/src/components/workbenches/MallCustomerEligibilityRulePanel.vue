<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import {
  operationsWorkbench,
  isCustomerEligibilityRuleValue,
  maxCustomerEligibilityRuleValue,
  type CustomerEligibilityRule,
} from '../../api/operations-workbench'
import Button from '../ui/Button.vue'
import { isScopeExpired, operationsError } from './operations-display'

const props = defineProps<{ token: string }>()
const emit = defineEmits<{ sessionFailure: [failure: unknown] }>()
const saved = ref<CustomerEligibilityRule>()
const newCustomerDays = ref<number | ''>('')
const maxCompletedOrders = ref<number | ''>('')
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref(false)
let request: AbortController | undefined

const dirty = computed(() => newCustomerDays.value !== saved.value?.newCustomerDays
  || maxCompletedOrders.value !== saved.value?.maxCompletedOrders)

function assign(rule: CustomerEligibilityRule) {
  saved.value = rule
  newCustomerDays.value = rule.newCustomerDays
  maxCompletedOrders.value = rule.maxCompletedOrders
}

async function load(interactive = false) {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const rule = await operationsWorkbench.getCustomerEligibilityRule({ token: props.token, signal: current.signal, interactive })
    if (!current.signal.aborted) assign(rule)
  } catch (failure) {
    if (!current.signal.aborted) handleFailure(failure, '加载老带新门槛失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

async function save() {
  if (!saved.value || saving.value || !dirty.value) return
  const days = newCustomerDays.value
  const orders = maxCompletedOrders.value
  success.value = false
  error.value = ''
  if (!isCustomerEligibilityRuleValue(days, 1)) {
    error.value = '注册天数须为 1 至 2147483647 之间的整数。'
    return
  }
  if (!isCustomerEligibilityRuleValue(orders, 0)) {
    error.value = '已完成订单数上限须为 0 至 2147483647 之间的整数。'
    return
  }

  const current = new AbortController()
  request = current
  saving.value = true
  try {
    const rule = await operationsWorkbench.saveCustomerEligibilityRule({ newCustomerDays: days, maxCompletedOrders: orders }, {
      token: props.token, signal: current.signal, interactive: true,
    })
    if (current.signal.aborted) return
    assign(rule)
    success.value = true
  } catch (failure) {
    if (!current.signal.aborted) handleFailure(failure, '保存老带新门槛失败，请重试。')
  } finally {
    if (request === current) saving.value = false
  }
}

function handleFailure(failure: unknown, fallback: string) {
  if (isScopeExpired(failure)) emit('sessionFailure', failure)
  else error.value = operationsError(failure, fallback)
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="wb-panel" aria-labelledby="mall-customer-rule-title" :aria-busy="loading || saving">
    <header class="wb-panel-heading">
      <h2 id="mall-customer-rule-title">老带新门槛</h2>
    </header>
    <div class="customer-rule-body">
      <p class="customer-rule-note">日常拼团和大促共用。保存后新团使用新门槛，已开的团继续使用开团时的规则。</p>
      <p v-if="loading" class="customer-rule-note" role="status">正在加载老带新门槛…</p>
      <div v-else-if="!saved" class="customer-rule-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load(true)">重试</Button></div>
      </div>
      <form v-else class="customer-rule-form" @submit.prevent="save" @input="success = false">
        <p class="customer-rule-note">同时满足以下两个条件的用户为新客。</p>
        <div class="customer-rule-fields">
          <label class="field-label">账号注册未满（天）
            <input
              v-model.number="newCustomerDays" class="field-input" type="number" inputmode="numeric"
              required min="1" :max="maxCustomerEligibilityRuleValue" step="1" :disabled="saving"
            />
          </label>
          <label class="field-label">已完成订单数上限（笔）
            <input
              v-model.number="maxCompletedOrders" class="field-input" type="number" inputmode="numeric"
              required min="0" :max="maxCustomerEligibilityRuleValue" step="1" :disabled="saving"
            />
          </label>
        </div>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="success" class="customer-rule-feedback" role="status">老带新门槛已保存。</p>
        <div class="wb-controls">
          <Button type="submit" :disabled="saving || !dirty">{{ saving ? '正在保存…' : '保存门槛' }}</Button>
        </div>
      </form>
    </div>
  </section>
</template>

<style scoped>
.customer-rule-body { display: grid; gap: 1rem; padding: 1rem; }
.customer-rule-form { display: grid; gap: .85rem; }
.customer-rule-note { margin: 0; color: var(--muted-foreground); }
.customer-rule-fields { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); gap: .75rem; max-width: 32rem; }
.customer-rule-fields .field-label { display: grid; gap: .375rem; min-width: 0; font-size: .88rem; }
.customer-rule-fields .field-input { width: 100%; }
.customer-rule-feedback { margin: 0; color: var(--positive); }
</style>
