<script setup lang="ts">
import { onUnmounted, ref, shallowRef } from 'vue'
import { Search, Package } from 'lucide-vue-next'
import { shopDailyApi, type ShopSku } from '../../api/shop-daily'
import Button from '../ui/Button.vue'
import { dailyFailure, isWorkspaceSessionFailure, money } from './daily-activity-fields'

const props = defineProps<{
  token: string
  selected: ShopSku | null
  savedQuote: boolean
  disabled: boolean
  searchSkus?: typeof shopDailyApi.search
}>()
const emit = defineEmits<{ select: [sku: ShopSku]; sessionFailure: [failure: unknown] }>()

const query = ref('')
const items = shallowRef<ShopSku[]>([])
const hasSearched = ref(false)
const cursor = ref<string | null>(null)
const busy = ref(false)
const error = ref('')
const isOpen = ref(!props.selected)
let activeKeyword = ''
let request: AbortController | undefined

async function search(append = false) {
  if (busy.value || props.disabled) return
  if (!append) {
    activeKeyword = query.value.trim()
    items.value = []
    cursor.value = null
    hasSearched.value = false
  }
  const current = new AbortController()
  request = current
  busy.value = true
  error.value = ''
  try {
    const result = await (props.searchSkus ?? shopDailyApi.search)(activeKeyword, append ? cursor.value : null,
      { token: props.token, signal: current.signal, interactive: true })
    if (current.signal.aborted) return
    const incoming = result.items.filter(item => item.status === 'SELLABLE')
    items.value = append ? [...new Map([...items.value, ...incoming].map(item => [item.skuId, item])).values()] : incoming
    cursor.value = result.nextCursor ?? null
    hasSearched.value = true
  } catch (failure) {
    if (current.signal.aborted) return
    if (isWorkspaceSessionFailure(failure)) emit('sessionFailure', failure)
    else error.value = dailyFailure(failure, '暂时无法查询商城商品，请稍后重试。')
  } finally {
    if (request === current) busy.value = false
  }
}

function choose(item: ShopSku) {
  emit('select', item)
  isOpen.value = false
  error.value = ''
}

function openPicker() {
  isOpen.value = true
  if (!hasSearched.value) void search()
}

onUnmounted(() => request?.abort())
</script>

<template>
  <div class="sku-picker">
    <div v-if="selected" class="sku-selection">
      <div class="sku-item-main">
        <img v-if="selected.imageUrl" :src="selected.imageUrl" alt="" referrerpolicy="no-referrer" width="40" height="40" />
        <Package v-else :size="20" aria-hidden="true" />
        <div>
          <strong>{{ selected.name }}</strong>
          <p>{{ selected.specification || selected.skuId }}</p>
        </div>
      </div>
      <span class="sku-price">{{ savedQuote ? '保存时原价' : '商城原价' }} {{ money(selected.originalPrice) }}</span>
      <Button v-if="!isOpen" variant="secondary" :disabled="disabled" @click="openPicker">更换商品</Button>
    </div>

    <div v-if="isOpen" class="sku-search">
      <div class="sku-search-bar">
        <label class="sr-only" for="daily-sku-keyword">商品名称或 SKU 编号</label>
        <input
          id="daily-sku-keyword" v-model="query" class="field-input" type="search" maxlength="64"
          placeholder="搜索商品名称或 SKU 编号" autocomplete="off" :disabled="disabled"
          @keydown.enter.prevent="search()"
        />
        <Button variant="secondary" :disabled="busy || disabled" @click="search()"><Search :size="16" aria-hidden="true" />搜索</Button>
        <Button v-if="selected" variant="ghost" :disabled="busy" @click="isOpen = false">收起</Button>
      </div>

      <p v-if="busy" class="sku-message" role="status">正在搜索商城商品…</p>
      <p v-else-if="error" class="form-error" role="alert">{{ error }}</p>
      <p v-else-if="hasSearched && !items.length" class="sku-message">没有找到可售商品，请更换关键词。</p>
      <ul v-if="items.length" class="sku-results" aria-label="商城商品搜索结果">
        <li v-for="item in items" :key="item.skuId">
          <div class="sku-item-main">
            <img v-if="item.imageUrl" :src="item.imageUrl" alt="" referrerpolicy="no-referrer" width="40" height="40" loading="lazy" />
            <Package v-else :size="20" aria-hidden="true" />
            <div>
              <strong>{{ item.name }}</strong>
              <p>{{ item.specification ? item.specification + ' · ' : '' }}{{ item.skuId }}</p>
            </div>
          </div>
          <span class="sku-price">{{ money(item.originalPrice) }}</span>
          <Button variant="secondary" :disabled="busy || disabled" :aria-label="'选择 ' + item.name" @click="choose(item)">选择</Button>
        </li>
      </ul>
      <div v-if="cursor" class="sku-more">
        <Button variant="ghost" :disabled="busy || disabled" @click="search(true)">加载更多商品</Button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.sku-picker, .sku-search { min-width: 0; display: grid; gap: .75rem; }
.sku-search-bar { display: flex; gap: .5rem; flex-wrap: wrap; }
.sku-search-bar .field-input { flex: 1 1 12rem; min-width: 0; }
.sku-selection, .sku-results li { display: flex; align-items: center; gap: .75rem; justify-content: space-between; min-width: 0; }
.sku-selection { padding: .75rem; background: var(--muted); border: 1px solid var(--border); border-radius: var(--radius); }
.sku-item-main { display: flex; align-items: center; gap: .625rem; flex: 1; min-width: 0; }
.sku-item-main :is(img,svg) { flex: none; }
.sku-item-main img { display: block; border-radius: .25rem; object-fit: cover; }
.sku-item-main strong, .sku-item-main p { overflow-wrap: anywhere; }
.sku-item-main p { margin: .125rem 0 0; color: var(--muted-foreground); font-size: .875rem; }
.sku-price { font-variant-numeric: tabular-nums; flex: none; }
.sku-results { list-style: none; margin: 0; padding: 0; border: 1px solid var(--border); border-radius: var(--radius); }
.sku-results li { padding: .625rem .75rem; }
.sku-results li + li { border-top: 1px solid var(--rule); }
.sku-message { margin: 0; color: var(--muted-foreground); }
.sku-more { display: flex; justify-content: end; }
@media (max-width: 550px) {
  .sku-selection { flex-wrap: wrap; }
  .sku-selection .sku-item-main { flex-basis: 100%; }
  .sku-results li { gap: .5rem; }
}
</style>
