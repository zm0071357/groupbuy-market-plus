<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import type { MallEndpointConfig, MallServicesApi, SkuServiceConfig } from '../../api/mall-services'
import Button from '../ui/Button.vue'
import MallEndpointFields from './MallEndpointFields.vue'
import { createEndpointDraft, hasEndpointEdits, validateEndpointConfiguration } from './endpoint-configuration'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ api: MallServicesApi; titleTag: 'h2' | 'h3'; mallId: string; globalEnabled: boolean | null }>()
const searchConfig = ref<MallEndpointConfig>()
const verifyConfig = ref<MallEndpointConfig>()
const search = ref(createEndpointDraft())
const verify = ref(createEndpointDraft())
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref('')
let request: AbortController | undefined

const searchEdited = computed(() => hasEndpointEdits(search.value, searchConfig.value))
const verifyEdited = computed(() => hasEndpointEdits(verify.value, verifyConfig.value))
const dirty = computed(() => searchEdited.value || verifyEdited.value)

function assign(config: SkuServiceConfig) {
  searchConfig.value = {
    url: config.searchUrl, bearerEnabled: config.searchBearerEnabled, credentialConfigured: config.searchCredentialConfigured,
  }
  verifyConfig.value = {
    url: config.verifyUrl, bearerEnabled: config.verifyBearerEnabled, credentialConfigured: config.verifyCredentialConfigured,
  }
  search.value = createEndpointDraft(searchConfig.value)
  verify.value = createEndpointDraft(verifyConfig.value)
}

function resetFeedback() {
  error.value = ''
  success.value = ''
}

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  resetFeedback()
  try {
    const config = await props.api.getSkuService(props.mallId, current.signal)
    if (!current.signal.aborted) assign(config)
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, '加载商品服务配置失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

async function save() {
  if (!searchConfig.value || !verifyConfig.value || props.globalEnabled === null || saving.value || !dirty.value) return
  resetFeedback()
  if (searchEdited.value) {
    error.value = validateEndpointConfiguration(search.value, searchConfig.value, props.globalEnabled, 'SKU 搜索地址')
  }
  if (!error.value && verifyEdited.value) {
    error.value = validateEndpointConfiguration(verify.value, verifyConfig.value, props.globalEnabled, 'SKU 复核地址')
  }
  if (error.value) return

  const current = new AbortController()
  request = current
  saving.value = true
  const input = {
    ...(searchEdited.value ? {
      searchUrl: search.value.url,
      searchBearerEnabled: search.value.bearerEnabled,
      searchCredential: search.value.credential || undefined,
    } : {}),
    ...(verifyEdited.value ? {
      verifyUrl: verify.value.url,
      verifyBearerEnabled: verify.value.bearerEnabled,
      verifyCredential: verify.value.credential || undefined,
    } : {}),
  }
  try {
    const config = await props.api.saveSkuService(props.mallId, input, current.signal)
    if (!current.signal.aborted) {
      assign(config)
      success.value = '商品服务配置已保存。'
    }
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, '保存商品服务配置失败，请重试。')
  } finally {
    if (request === current) saving.value = false
  }
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="developer-section" aria-labelledby="mall-sku-service-title">
    <div class="developer-settings">
      <div class="developer-section-copy">
        <component :is="titleTag" id="mall-sku-service-title">商品服务</component>
        <p>配置商城提供的 SKU 搜索和开场前复核接口。</p>
      </div>
      <p v-if="loading" class="developer-row-meta" role="status">正在加载商品服务配置…</p>
      <div v-else-if="!searchConfig || !verifyConfig" class="developer-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load">重试</Button></div>
      </div>
      <form v-else class="developer-form" :aria-busy="saving" novalidate @submit.prevent="save" @input="resetFeedback">
        <MallEndpointFields v-model="search" id="mall-sku-search" url-label="SKU 搜索地址" service-name="SKU 搜索"
          :saved="searchConfig" :global-enabled="globalEnabled" :saving="saving"
          :url-required="Boolean(searchConfig.url) || search.bearerEnabled || Boolean(search.credential)" />
        <MallEndpointFields v-model="verify" id="mall-sku-verify" url-label="SKU 复核地址" service-name="SKU 复核"
          :saved="verifyConfig" :global-enabled="globalEnabled" :saving="saving"
          :url-required="Boolean(verifyConfig.url) || verify.bearerEnabled || Boolean(verify.credential)" />
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="success" class="developer-feedback" role="status">{{ success }}</p>
        <div class="developer-actions">
          <Button type="submit" :disabled="globalEnabled === null || saving || !dirty">
            {{ saving ? '正在保存…' : '保存商品服务' }}
          </Button>
        </div>
      </form>
    </div>
  </section>
</template>
