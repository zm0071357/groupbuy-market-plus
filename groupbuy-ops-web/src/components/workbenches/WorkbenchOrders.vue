<script setup lang="ts">
import { computed, onUnmounted, ref, shallowRef, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { operationsWorkbench, type WorkbenchOrder } from '../../api/operations-workbench'
import type { WorkspacePage } from '../../api/shop-workspace'
import Button from '../ui/Button.vue'
import MallShopSelect from './MallShopSelect.vue'
import WorkbenchPagination from './WorkbenchPagination.vue'
import { dayAfter, dayStart, formatOperationsTime, isScopeExpired, operationsError, orderMoney, orderStatuses, teamStatuses } from './operations-display'
import './workbenches.css'

const props = defineProps<{
  scope: 'mall' | 'shop'
  token: string
  merchantId?: string
  activityId?: string
  teamId?: string
  embedded?: boolean
}>()
const emit = defineEmits<{ sessionFailure: [failure: unknown] }>()
const number = ref('')
const merchant = ref('')
const activity = ref('')
const from = ref('')
const to = ref('')
const status = ref('')
const busy = ref(false)
const error = ref('')
const result = shallowRef<WorkspacePage<WorkbenchOrder>>()
const applied = shallowRef<{ merchantId?: string; activityId?: string; teamId?: string; outTradeNo?: string; status?: string; from?: string; to?: string }>({})
const queryMode = computed(() => Boolean(applied.value.outTradeNo))
let request: AbortController | undefined
let attemptedPage = 1

function context() {
  return { merchantId: props.scope === 'mall' ? props.merchantId : undefined, activityId: props.activityId, teamId: props.teamId }
}

async function load(page = 1, interactive = true) {
  request?.abort()
  const current = new AbortController()
  request = current
  attemptedPage = page
  error.value = ''
  busy.value = true
  try {
    const query = { ...applied.value, page }
    const options = { token: props.token, signal: current.signal, interactive }
    const data = props.scope === 'mall'
      ? await operationsWorkbench.mallOrders(query, options)
      : await operationsWorkbench.shopOrders(query, options)
    if (!current.signal.aborted) result.value = data
  } catch (failure) {
    if (current.signal.aborted) return
    if (isScopeExpired(failure)) emit('sessionFailure', failure)
    else error.value = operationsError(failure, '暂时无法加载拼团订单，请重试。')
  } finally {
    if (request === current) busy.value = false
  }
}

function exactOrder() {
  const outTradeNo = number.value.trim()
  if (!/^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$/.test(outTradeNo)) {
    error.value = '请输入完整的商城单号。'
    return
  }
  applied.value = { ...context(), outTradeNo }
  result.value = undefined
  void load()
}

function filterOrders() {
  if (from.value && to.value && from.value > to.value) {
    error.value = '结束日期不能早于开始日期。'
    return
  }
  const activityId = activity.value.trim()
  if (activityId && !/^[1-9]\d{0,18}$/.test(activityId)) {
    error.value = '请输入有效的活动编号。'
    return
  }
  applied.value = {
    ...context(),
    merchantId: props.scope === 'mall' ? props.merchantId || merchant.value || undefined : undefined,
    activityId: props.activityId || activityId || undefined,
    status: status.value || undefined,
    from: dayStart(from.value),
    to: dayAfter(to.value),
  }
  number.value = ''
  result.value = undefined
  void load()
}

function teamLink(row: WorkbenchOrder) {
  return props.scope === 'mall'
    ? { name: 'mall-workspace', query: { panel: 'teams', merchant: row.merchantId, activity: row.activityId, team: row.teamId } }
    : { name: 'shop-workspace', query: { activity: row.activityId, team: row.teamId } }
}

watch(() => [props.scope, props.token, props.merchantId, props.activityId, props.teamId], () => {
  applied.value = context()
  result.value = undefined
  void load(1, false)
}, { immediate: true })
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="wb-comfort" aria-label="拼团订单">
    <template v-if="!embedded">
      <form class="wb-search" aria-label="按商城单号查询" @submit.prevent="exactOrder">
        <label>商城单号
          <input v-model="number" class="field-input technical-id" type="search" maxlength="64" placeholder="输入完整单号" />
        </label>
        <Button type="submit" :disabled="busy">查单</Button>
      </form>
      <form class="wb-toolbar" aria-label="订单筛选" @submit.prevent="filterOrders">
        <MallShopSelect v-if="scope === 'mall' && !merchantId" v-model="merchant" :token="token" @session-failure="emit('sessionFailure', $event)" />
        <label v-if="!activityId">活动编号<input v-model="activity" class="field-input technical-id" inputmode="numeric" maxlength="19" /></label>
        <label>订单状态
          <select v-model="status" class="field-input">
            <option value="">全部状态</option>
            <option v-for="(label, key) in orderStatuses" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>
        <label>锁单开始日期<input v-model="from" class="field-input" type="date" /></label>
        <label>锁单结束日期<input v-model="to" class="field-input" type="date" /></label>
        <Button type="submit" variant="secondary" :disabled="busy">筛选</Button>
      </form>
    </template>

    <div v-if="error" class="wb-inline-error" role="alert">
      <p>{{ error }}</p>
      <Button variant="secondary" :disabled="busy" @click="load(attemptedPage)">重试</Button>
    </div>
    <div class="wb-panel" :aria-busy="busy">
      <header class="wb-panel-heading">
        <h2>{{ embedded ? '参与订单' : queryMode ? '商城单号查询结果' : '拼团订单' }}</h2>
        <span v-if="!embedded && !queryMode && !applied.from && !applied.to" class="wb-count">最近 7 天 · 按锁单时间倒序</span>
      </header>
      <p v-if="busy && !result" class="wb-state" role="status">正在加载订单…</p>
      <p v-else-if="result && !result.items.length" class="wb-state">暂无符合条件的拼团订单</p>
      <table v-else-if="result" class="wb-table">
        <caption class="sr-only">拼团订单查询结果</caption>
        <thead>
          <tr><th scope="col">商城单号</th><th v-if="scope === 'mall' && !embedded" scope="col">店铺</th><th scope="col">活动与组队</th><th scope="col" class="wb-number">拼团应付</th><th scope="col">锁单时间</th><th scope="col">订单状态</th><th scope="col">组队结果</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in result.items" :key="row.outTradeNo">
            <th scope="row" class="technical-id">{{ row.outTradeNo }}</th>
            <td v-if="scope === 'mall' && !embedded"><span class="wb-mobile-label">店铺</span>{{ row.shopName || row.merchantId }}</td>
            <td>
              <span class="wb-mobile-label">活动与组队</span>
              <span>{{ row.activityName || row.activityId || '—' }}<br v-if="row.teamId">
                <RouterLink v-if="row.activityId && row.teamId && !embedded" class="wb-link technical-id" :to="teamLink(row)">{{ row.teamId }}</RouterLink>
                <span v-else class="technical-id">{{ row.teamId }}</span>
              </span>
            </td>
            <td class="wb-number"><span class="wb-mobile-label">拼团应付</span>{{ orderMoney(row.payPrice) }}</td>
            <td><span class="wb-mobile-label">锁单时间</span><time :datetime="row.lockedAt">{{ formatOperationsTime(row.lockedAt) }}</time></td>
            <td><span class="wb-mobile-label">订单状态</span><span class="wb-tag" :data-status="row.status">{{ orderStatuses[row.status] ?? '状态待确认' }}</span></td>
            <td><span class="wb-mobile-label">组队结果</span><span class="wb-tag" :data-status="row.teamStatus">{{ row.teamStatus ? teamStatuses[row.teamStatus] ?? '状态待确认' : '—' }}</span></td>
          </tr>
        </tbody>
      </table>
      <WorkbenchPagination v-if="result" :page="result.page" :has-more="result.hasMore" :busy="busy" @change="load" />
    </div>
  </section>
</template>
