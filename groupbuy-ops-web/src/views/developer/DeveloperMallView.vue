<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ChevronLeft, RefreshCw } from 'lucide-vue-next'
import { MerchantApiError } from '../../api/merchant'
import { developerMallsApi, type DeveloperMall } from '../../api/developer-malls'
import Button from '../../components/ui/Button.vue'
import MallBearerPolicyPanel from '../../components/developer-malls/MallBearerPolicyPanel.vue'
import MallCredentialPanel from '../../components/developer-malls/MallCredentialPanel.vue'
import MallEndpointPanel from '../../components/developer-malls/MallEndpointPanel.vue'
import MallSkuServicePanel from '../../components/developer-malls/MallSkuServicePanel.vue'
import MallTeamPanel from '../../components/developer-malls/MallTeamPanel.vue'
import { permissionText } from '../../components/developer-malls/display'
import { developerMallError } from '../../components/developer-malls/useCursorPage'
import '../../components/developer-malls/developer-malls.css'

const route = useRoute()
const mallId = computed(() => String(route.params.mallId))
const mall = ref<DeveloperMall | null>(null)
const globalBearerEnabled = ref<boolean | null>(null)
const loading = ref(false)
const error = ref('')
const unavailable = ref(false)
let request: AbortController | undefined

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  const id = mallId.value
  mall.value = null
  globalBearerEnabled.value = null
  loading.value = true
  error.value = ''
  unavailable.value = false
  try {
    const result = await developerMallsApi.get(id, current.signal)
    if (current.signal.aborted) return
    if (result?.mallId !== id || !Array.isArray(result.permissions)) {
      error.value = '商城接入信息异常，请重试。'
      return
    }
    mall.value = result
  } catch (failure) {
    if (!current.signal.aborted) {
      unavailable.value = failure instanceof MerchantApiError && failure.status === 403
      error.value = unavailable.value ? '你当前没有访问这个商城的权限。若历史商城尚未确认负责人，请联系团一团平台运营核验。'
        : developerMallError(failure, '加载商城接入信息失败，请重试。')
    }
  } finally {
    if (request === current) loading.value = false
  }
}

watch(mallId, () => void load(), { immediate: true })
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="developer-page developer-detail-page" aria-labelledby="developer-mall-title">
    <RouterLink :to="{ name: 'developer-malls' }" class="developer-back">
      <ChevronLeft :size="16" aria-hidden="true" /> 我的商城
    </RouterLink>
    <header class="developer-heading">
      <div class="developer-heading-content">
        <h1 id="developer-mall-title" tabindex="-1">{{ mall?.mallName ?? '商城接入' }}</h1>
        <dl v-if="mall" class="developer-mall-meta">
          <div><dt>商城编号</dt><dd class="technical-id">{{ mall.mallId }}</dd></div>
          <div><dt>我的权限</dt><dd>{{ mall.owner ? '接入负责人' : permissionText(mall.permissions) }}</dd></div>
        </dl>
      </div>
      <Button variant="ghost" :disabled="loading" @click="load()">
        <RefreshCw :size="16" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <div v-if="loading || error" class="developer-list developer-list-state">
      <p v-if="loading" role="status">正在加载商城接入信息…</p>
      <template v-else>
        <p class="form-error" role="alert">{{ error }}</p>
        <RouterLink v-if="unavailable" :to="{ name: 'developer-malls' }" class="button button-secondary">返回我的商城</RouterLink>
        <Button v-else variant="secondary" @click="load()">重试</Button>
      </template>
    </div>
    <template v-else-if="mall">
      <MallCredentialPanel v-if="mall.owner || mall.permissions.includes('CREDENTIAL')" :mall-id="mall.mallId" />
      <template v-if="mall.owner || mall.permissions.includes('CONFIGURATION')">
        <MallBearerPolicyPanel :key="'bearer-' + mall.mallId" v-model="globalBearerEnabled" :mall-id="mall.mallId" />
        <MallEndpointPanel :key="'authorization-' + mall.mallId" kind="shopAuthorization"
          :mall-id="mall.mallId" :global-enabled="globalBearerEnabled" />
        <MallEndpointPanel :key="'directory-' + mall.mallId" kind="shopDirectory"
          :mall-id="mall.mallId" :global-enabled="globalBearerEnabled" />
        <MallSkuServicePanel :key="'sku-' + mall.mallId" :mall-id="mall.mallId" :global-enabled="globalBearerEnabled" />
        <MallEndpointPanel :key="'customer-profile-' + mall.mallId" kind="customerProfile"
          :mall-id="mall.mallId" :global-enabled="globalBearerEnabled" />
      </template>
      <MallTeamPanel v-if="mall.owner" :mall-id="mall.mallId" />
      <RouterLink v-else :to="{ name: 'developer-collaboration' }" class="developer-back">
        查看邀请与交接
      </RouterLink>
    </template>
  </section>
</template>
