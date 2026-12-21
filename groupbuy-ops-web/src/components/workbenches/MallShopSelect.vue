<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { operationsWorkbench, type WorkbenchShop } from '../../api/operations-workbench'
import { isScopeExpired, operationsError } from './operations-display'
import Button from '../ui/Button.vue'

const props = defineProps<{ token: string; modelValue: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string]; sessionFailure: [failure: unknown] }>()
const shops = ref<WorkbenchShop[]>([])
const page = ref(1)
const hasMore = ref(false)
const busy = ref(false)
const error = ref('')
let request: AbortController | undefined

async function load(next: number) {
  if (busy.value) return
  const current = new AbortController()
  request = current
  busy.value = true
  error.value = ''
  try {
    const result = await operationsWorkbench.shops({ page: next, size: 20 }, { token: props.token, signal: current.signal })
    if (current.signal.aborted) return
    const existing = new Set(shops.value.map(shop => shop.merchantId))
    shops.value.push(...result.items.filter(shop => !existing.has(shop.merchantId)))
    page.value = result.page
    hasMore.value = result.hasMore
  } catch (failure) {
    if (current.signal.aborted) return
    if (isScopeExpired(failure)) emit('sessionFailure', failure)
    else error.value = operationsError(failure, '暂时无法加载店铺筛选项。')
  } finally {
    if (!current.signal.aborted) busy.value = false
  }
}

onMounted(() => void load(1))
onUnmounted(() => request?.abort())
</script>

<template>
  <label>店铺
    <select class="field-input" :value="modelValue" @change="$emit('update:modelValue', ($event.target as HTMLSelectElement).value)">
      <option value="">全部店铺</option>
      <option v-if="modelValue && !shops.some(shop => shop.merchantId === modelValue)" :value="modelValue">当前店铺</option>
      <option v-for="shop in shops" :key="shop.merchantId" :value="shop.merchantId">{{ shop.shopName || shop.externalShopId }}</option>
    </select>
  </label>
  <Button v-if="hasMore" variant="secondary" :disabled="busy" @click="load(page + 1)">加载更多店铺</Button>
  <Button v-if="error" variant="secondary" :title="error" :disabled="busy" @click="load(shops.length ? page + 1 : 1)">重试加载店铺</Button>
</template>
