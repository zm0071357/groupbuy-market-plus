<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ChevronLeft, RefreshCw } from 'lucide-vue-next'
import { errorMessage, merchantApi, type Shop } from '../../api/merchant'
import Button from '../../components/ui/Button.vue'
import '../../components/workflows/workflows.css'

const route = useRoute()
const id = computed(() => String(route.params.id))
const shop = ref<Shop | null>(null)
const loading = ref(true)
const error = ref('')
let request: AbortController | undefined

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const result = await merchantApi.getShop(id.value, current.signal)
    if (!current.signal.aborted) shop.value = result
  } catch (failure) {
    if (!current.signal.aborted) {
      shop.value = null
      error.value = errorMessage(failure, '商铺信息加载失败，请重试。')
    }
  } finally {
    if (request === current) loading.value = false
  }
}

watch(id, () => {
  shop.value = null
  void load()
}, { immediate: true })
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="workflow-view" aria-labelledby="shop-workspace-title">
    <RouterLink :to="{ name: 'merchant-shops' }" class="workflow-list-link">
      <ChevronLeft :size="16" aria-hidden="true" /> 我的商铺
    </RouterLink>
    <header class="workflow-heading shop-workspace-heading">
      <h1 id="shop-workspace-title" tabindex="-1">商铺工作区</h1>
      <Button v-if="shop" variant="secondary" :disabled="loading" @click="load()">
        <RefreshCw :size="16" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <section class="workflow-panel workflow-panel-body" aria-label="商铺信息" :aria-busy="loading">
      <p v-if="loading" class="workflow-state" role="status">正在加载商铺信息</p>
      <div v-else-if="error" class="workflow-state">
        <p class="form-error" role="alert">{{ error }}</p>
        <Button variant="secondary" @click="load()">重试</Button>
      </div>
      <template v-else-if="shop">
        <h2>{{ shop.shopName }}</h2>
        <dl class="workflow-detail">
          <div><dt>所属商城</dt><dd class="technical-id">{{ shop.mallId }}</dd></div>
          <div><dt>商城侧商铺编号</dt><dd class="technical-id">{{ shop.externalShopId }}</dd></div>
          <div><dt>商铺账号编号</dt><dd class="technical-id">{{ shop.shopAccountId }}</dd></div>
        </dl>
        <RouterLink :to="{ name: 'shop-campaigns', params: { id: shop.shopAccountId } }" class="workflow-list-link shop-campaign-link">
          大促报名
        </RouterLink>
      </template>
    </section>
  </section>
</template>

<style scoped>
.shop-workspace-heading { margin-top: .625rem; }
.workflow-panel-body h2 { overflow-wrap: anywhere; }
.workflow-detail { margin-bottom: 0; }
.shop-campaign-link { margin-top: 1rem; }
</style>
