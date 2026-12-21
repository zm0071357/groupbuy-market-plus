<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { developerMallsApi, type ShopAuthorizationConfig } from '../../api/developer-malls'
import Button from '../ui/Button.vue'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ mallId: string }>()
const saved = ref<ShopAuthorizationConfig>()
const verificationUrl = ref('')
const credential = ref('')
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref('')
let request: AbortController | undefined

const credentialRequired = computed(() => !saved.value?.credentialConfigured || verificationUrl.value !== saved.value.verificationUrl)
const dirty = computed(() => verificationUrl.value !== (saved.value?.verificationUrl ?? '') || Boolean(credential.value))
const credentialHelp = computed(() => credentialRequired.value
  ? '首次配置或更换核验地址时，请填写新凭证。'
  : '已配置凭证，留空可继续使用。')

function assign(config: ShopAuthorizationConfig) {
  saved.value = config
  verificationUrl.value = config.verificationUrl ?? ''
  credential.value = ''
}

async function load() {
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const config = await developerMallsApi.getShopAuthorization(props.mallId, current.signal)
    if (!current.signal.aborted) assign(config)
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, '加载授权核验配置失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

function validationError() {
  let url: URL
  try {
    url = new URL(verificationUrl.value)
  } catch {
    return '请输入完整的 HTTPS 核验地址。'
  }
  if (url.protocol !== 'https:' || url.username || url.password || /[?#]/.test(verificationUrl.value)) {
    return '请输入完整的 HTTPS 核验地址，地址中不能包含登录信息、查询参数或片段。'
  }
  if (verificationUrl.value.length > 1024) return '核验地址最多 1024 个字符。'
  if (!credential.value && credentialRequired.value) return '请填写服务凭证。'
  if (credential.value && (credential.value.length < 32 || credential.value.length > 512 || !/^[A-Za-z0-9._~+\/-]+=*$/.test(credential.value))) {
    return '服务凭证须为 32 至 512 个符合 Bearer 凭证格式的字符。'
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
  const input = { verificationUrl: verificationUrl.value, ...(credential.value ? { credential: credential.value } : {}) }

  try {
    const config = await developerMallsApi.saveShopAuthorization(props.mallId, input, current.signal)
    if (current.signal.aborted) return
    assign(config)
    success.value = '授权核验配置已保存。'
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, '保存授权核验配置失败，请重试。')
  } finally {
    if (request === current) saving.value = false
  }
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="developer-section" aria-labelledby="mall-shop-auth-title">
    <div class="developer-settings">
      <div class="developer-section-copy">
        <h2 id="mall-shop-auth-title">店铺授权核验</h2>
        <p>团一团在处理店铺业务请求前，通过此接口核对员工登录、店铺权限和拼团资格。</p>
      </div>
      <p v-if="loading" class="developer-row-meta" role="status">正在加载授权核验配置…</p>
      <div v-else-if="!saved" class="developer-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load">重试</Button></div>
      </div>
      <form v-else class="developer-form" :aria-busy="saving" @submit.prevent="save" @input="success = ''">
        <label class="field-label">HTTPS 核验地址
          <input
            v-model.trim="verificationUrl" class="field-input technical-id" type="url" required
            maxlength="1024" autocomplete="off" spellcheck="false" :disabled="saving"
          />
        </label>
        <label class="field-label">服务凭证
          <input
            v-model="credential" class="field-input technical-id" type="password" :required="credentialRequired"
            minlength="32" maxlength="512" autocomplete="new-password" spellcheck="false"
            :disabled="saving" aria-describedby="shop-authorization-credential-help"
          />
          <span id="shop-authorization-credential-help" class="developer-row-meta credential-help">{{ credentialHelp }}</span>
        </label>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="success" class="developer-feedback" role="status">{{ success }}</p>
        <div class="developer-actions">
          <Button type="submit" :disabled="saving || !dirty">{{ saving ? '正在保存…' : '保存配置' }}</Button>
        </div>
      </form>
    </div>
  </section>
</template>

<style scoped>
.credential-help { font-weight: 400; }
</style>
