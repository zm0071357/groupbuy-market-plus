<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { developerMallsApi, type SkuServiceConfig } from '../../api/developer-malls'
import Button from '../ui/Button.vue'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ mallId: string }>()
const saved = ref<SkuServiceConfig>()
const searchUrl = ref('')
const verifyUrl = ref('')
const credential = ref('')
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref('')
let request: AbortController | undefined

const changedAddress = computed(() => searchUrl.value !== (saved.value?.searchUrl ?? '') || verifyUrl.value !== (saved.value?.verifyUrl ?? ''))
const credentialRequired = computed(() => !saved.value?.credentialConfigured || changedAddress.value)
const dirty = computed(() => changedAddress.value || Boolean(credential.value))

function assign(config: SkuServiceConfig) {
  saved.value = config
  searchUrl.value = config.searchUrl ?? ''
  verifyUrl.value = config.verifyUrl ?? ''
  credential.value = ''
}

async function load() {
  const current = new AbortController()
  request?.abort()
  request = current
  loading.value = true
  error.value = ''
  try {
    const config = await developerMallsApi.getSkuService(props.mallId, current.signal)
    if (!current.signal.aborted) assign(config)
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, '加载商品服务配置失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

function validUrl(raw: string) {
  try {
    const url = new URL(raw)
    return raw.length <= 1024 && url.protocol === 'https:' && !url.username && !url.password && !/[?#]/.test(raw)
  } catch {
    return false
  }
}

function validationError() {
  if (!validUrl(searchUrl.value) || !validUrl(verifyUrl.value)) {
    return '搜索和复核地址须为完整 HTTPS 地址，最多 1024 个字符，且不能包含登录信息、查询参数或片段。'
  }
  if (!credential.value && credentialRequired.value) return '请填写商品服务凭证。'
  if (credential.value && (credential.value.length < 32 || credential.value.length > 512 || !/^[A-Za-z0-9._~+\/-]+=*$/.test(credential.value))) {
    return '服务凭证须为 32 至 512 个符合 Bearer 格式的字符。'
  }
  return ''
}

async function save() {
  if (!saved.value || saving.value || !dirty.value) return
  success.value = ''
  error.value = validationError()
  if (error.value) return
  const current = new AbortController()
  request = current
  saving.value = true
  const input = {
    searchUrl: searchUrl.value,
    verifyUrl: verifyUrl.value,
    ...(credential.value ? { credential: credential.value } : {}),
  }
  try {
    const config = await developerMallsApi.saveSkuService(props.mallId, input, current.signal)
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
        <h2 id="mall-sku-service-title">商品服务</h2>
        <p>配置商城提供的 SKU 搜索和开场前复核接口。</p>
      </div>
      <p v-if="loading" class="developer-row-meta" role="status">正在加载商品服务配置…</p>
      <div v-else-if="!saved" class="developer-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load">重试</Button></div>
      </div>
      <form v-else class="developer-form" :aria-busy="saving" @submit.prevent="save" @input="success = ''">
        <label class="field-label">SKU 搜索地址
          <input v-model.trim="searchUrl" class="field-input technical-id" type="url" required maxlength="1024" autocomplete="off" spellcheck="false" :disabled="saving" />
        </label>
        <label class="field-label">SKU 复核地址
          <input v-model.trim="verifyUrl" class="field-input technical-id" type="url" required maxlength="1024" autocomplete="off" spellcheck="false" :disabled="saving" />
        </label>
        <label class="field-label">商品服务凭证
          <input
            v-model="credential" class="field-input technical-id" type="password" :required="credentialRequired"
            minlength="32" maxlength="512" autocomplete="new-password" spellcheck="false"
            :disabled="saving" aria-describedby="mall-sku-credential-help"
          />
          <span id="mall-sku-credential-help" class="developer-row-meta credential-help">
            {{ credentialRequired ? '首次配置或更换任一地址时，请填写新凭证。' : '已配置凭证，留空可继续使用。' }}
          </span>
        </label>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="success" class="developer-feedback" role="status">{{ success }}</p>
        <div class="developer-actions">
          <Button type="submit" :disabled="saving || !dirty">{{ saving ? '正在保存…' : '保存商品服务' }}</Button>
        </div>
      </form>
    </div>
  </section>
</template>

<style scoped>
.credential-help { font-weight: 400; }
</style>
