<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { RouterLink } from 'vue-router'
import { operationsWorkbench, type ShopHome } from '../../api/operations-workbench'
import { dailyStatusLabels, type DailyActivity } from '../../api/shop-daily'
import { canEditDaily } from '../shop-daily/daily-activity-fields'
import Button from '../ui/Button.vue'
import { formatOperationsTime, isScopeExpired, operationsError } from './operations-display'
import './workbenches.css'

const props = defineProps<{ token: string; manage: boolean }>()
const emit = defineEmits<{ sessionFailure: [failure: unknown] }>()
const summary = shallowRef<ShopHome>()
const loading = ref(false)
const error = ref('')
const groups = computed(() => [
  { key: 'attention', label: '需要处理', empty: '暂无需要处理的活动', items: summary.value?.attention ?? [] },
  { key: 'upcoming', label: '即将开场', empty: '暂无待开场的活动', items: summary.value?.upcoming ?? [] },
  { key: 'active', label: '正在售卖', empty: '暂无正在售卖的活动', items: summary.value?.active ?? [] },
])
let request: AbortController | undefined

async function load(interactive = false) {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const data = await operationsWorkbench.shopHome({ token: props.token, signal: current.signal, interactive })
    if (!current.signal.aborted) summary.value = data
  } catch (failure) {
    if (current.signal.aborted) return
    if (isScopeExpired(failure)) emit('sessionFailure', failure)
    else error.value = operationsError(failure, '暂时无法加载本店待办，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

function editLink(item: DailyActivity) {
  return { name: 'shop-workspace', query: { view: 'daily', daily: item.id, mode: 'edit' } }
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <div :aria-busy="loading">
    <div v-if="error" class="wb-inline-error" role="alert">
      <p>{{ error }}</p><Button variant="secondary" @click="load(true)">重试</Button>
    </div>
    <p v-if="loading && !summary" class="wb-state" role="status">正在加载本店活动…</p>
    <template v-if="summary">
      <section v-for="group in groups" :key="group.key" class="wb-panel">
        <header class="wb-panel-heading"><h2>{{ group.label }}</h2></header>
        <p v-if="!group.items.length" class="wb-state">{{ group.empty }}</p>
        <table v-else class="wb-table">
          <caption class="sr-only">{{ group.label }}</caption>
          <thead><tr><th scope="col">活动</th><th scope="col">商品</th><th scope="col">开场时间</th><th scope="col">状态</th><th v-if="manage && group.key !== 'active'" scope="col">操作</th></tr></thead>
          <tbody>
            <tr v-for="item in group.items" :key="item.id">
              <th scope="row">
                <RouterLink class="wb-link" :to="{ name: 'shop-workspace', query: { view: 'daily', daily: item.id } }">{{ item.name }}</RouterLink>
              </th>
              <td><span class="wb-mobile-label">商品</span>{{ item.goodsName || item.skuId || '—' }}</td>
              <td><span class="wb-mobile-label">开场时间</span><time :datetime="item.startTime">{{ formatOperationsTime(item.startTime) }}</time></td>
              <td><span class="wb-mobile-label">状态</span><span class="wb-tag" :data-status="item.status">{{ dailyStatusLabels[item.status] ?? '状态待确认' }}<small v-if="item.reason"><br>{{ item.reason }}</small></span></td>
              <td v-if="manage && group.key !== 'active'">
                <span class="wb-mobile-label">操作</span>
                <RouterLink v-if="canEditDaily(item)" class="wb-link" :to="editLink(item)">{{ group.key === 'attention' ? '调整排期' : '编辑活动' }}</RouterLink>
                <span v-else>—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </section>
    </template>
  </div>
</template>
