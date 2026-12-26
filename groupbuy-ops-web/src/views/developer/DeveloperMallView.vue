<script setup lang="ts">
import { computed, defineAsyncComponent, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ChevronLeft, RefreshCw } from 'lucide-vue-next'
import { MerchantApiError } from '../../api/merchant'
import { developerMallsApi, type DeveloperMall } from '../../api/developer-malls'
import { developerMallServicesApi } from '../../api/mall-services'
import MallStandardSetup from '../../components/developer-malls/MallStandardSetup.vue'
import MallServicesPanels from '../../components/developer-malls/MallServicesPanels.vue'
import Button from '../../components/ui/Button.vue'
import MallWebhookKeyPanel from '../../components/developer-malls/MallWebhookKeyPanel.vue'
import MallCredentialPanel from '../../components/developer-malls/MallCredentialPanel.vue'
import MallTeamPanel from '../../components/developer-malls/MallTeamPanel.vue'
import { permissionText } from '../../components/developer-malls/display'
import { developerMallError } from '../../components/developer-malls/useCursorPage'
import '../../components/developer-malls/developer-malls.css'
import '../../components/developer-malls/developer-tools.css'

const TestTargetPanel = defineAsyncComponent(() => import('../../components/developer-malls/TestTargetPanel.vue'))
const IntegrationCenter = defineAsyncComponent(() => import('../../components/developer-malls/IntegrationCenter.vue'))
const DeveloperCalls = defineAsyncComponent(() => import('../../components/developer-malls/DeveloperCalls.vue'))

const route = useRoute()
const serviceVersion = ref(0)
const mallId = computed(() => String(route.params.mallId))
const mall = ref<DeveloperMall | null>(null)
const configure = computed(() => !!(mall.value?.owner || mall.value?.permissions.includes('CONFIGURATION')))
const integration = computed(() => !!(mall.value?.owner || mall.value?.permissions.includes('INTEGRATION')))
const logs = computed(() => !!(mall.value?.owner || mall.value?.permissions.includes('LOGS')))
const sections = computed(() => [
  { name:'setup', title:'接入配置' },
  ...(integration.value ? [{ name:'integration', title:'联调中心' }] : []),
  ...(logs.value ? [{ name:'trace', title:'交易追踪' },{ name:'logs', title:'调用日志' }] : []),
])
const view = computed(() => typeof route.query.view === 'string' ? route.query.view : 'setup')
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
      <nav v-if="sections.length>1" class="tools-tabs" aria-label="商城开发工具">
        <RouterLink v-for="section in sections" :key="section.name"
          :to="{name:'developer-mall', params:{mallId:mall.mallId}, query:section.name==='setup'?{}:{view:section.name}}"
          :aria-current-value="view===section.name?'page':false">
          {{ section.title }}
        </RouterLink>
      </nav>
      <IntegrationCenter v-if="view==='integration' && integration" :key="mall.mallId" :mall-id="mall.mallId"
        :can-configure="configure" :can-read-logs="logs" @forbidden="load" />
      <DeveloperCalls v-else-if="(view==='trace' || view==='logs') && logs" :key="route.fullPath"
        :mall-id="mall.mallId" :tracing="view==='trace'" @forbidden="load" />
      <p v-else-if="view!=='setup'" class="form-error" role="alert">当前账号无权使用此工具，请联系商城负责人授权。</p>
      <template v-else>
        <MallCredentialPanel v-if="mall.owner || mall.permissions.includes('CREDENTIAL')" :mall-id="mall.mallId" />
        <MallWebhookKeyPanel v-if="mall.owner || mall.permissions.includes('WEBHOOK_KEY')"
          :key="`webhook-${mall.mallId}`" :mall-id="mall.mallId" />
        <TestTargetPanel v-if="configure" :key="'target-'+mall.mallId" :mall-id="mall.mallId" @forbidden="load" />
        <MallStandardSetup v-if="mall.owner || mall.permissions.includes('CONFIGURATION')" :key="'setup-' + mall.mallId"
          :mall-id="mall.mallId" @saved="serviceVersion++" />
        <MallServicesPanels v-if="mall.owner || mall.permissions.includes('CONFIGURATION')" :key="mall.mallId + ':' + serviceVersion"
          :mall-id="mall.mallId" :api="developerMallServicesApi" title-tag="h2" />
        <MallTeamPanel v-if="mall.owner" :mall-id="mall.mallId" />
        <RouterLink v-else :to="{ name: 'developer-collaboration' }" class="developer-back">
          查看邀请与交接
        </RouterLink>
      </template>
    </template>
  </section>
</template>
