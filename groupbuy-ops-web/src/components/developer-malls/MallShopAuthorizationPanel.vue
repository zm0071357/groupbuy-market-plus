<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { developerMallsApi } from '../../api/developer-malls'
import Button from '../ui/Button.vue'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ mallId: string; directory?: boolean }>()
const title = props.directory ? '店铺资料服务' : '店铺授权核验'
const urlLabel = props.directory ? '查询地址' : '核验地址'
const panelId = props.directory ? 'mall-shop-directory' : 'mall-shop-auth'
const saved = ref<{ url: string | null; credentialConfigured: boolean }>()
const formUrl = ref('')
const credential = ref('')
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref('')
let request: AbortController | undefined

const credentialRequired = computed(() => !saved.value?.credentialConfigured || formUrl.value !== saved.value.url)
const dirty = computed(() => formUrl.value !== (saved.value?.url ?? '') || Boolean(credential.value))
const credentialHelp = computed(() => credentialRequired.value
  ? '首次配置或更换地址时，请填写新凭证。'
  : '已配置凭证，留空可继续使用。')

function assign(url: string | null, credentialConfigured: boolean) {
  saved.value = { url, credentialConfigured }
  formUrl.value = url ?? ''
  credential.value = ''
}

async function load() {
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const config = props.directory
      ? await developerMallsApi.getShopDirectory(props.mallId, current.signal)
      : await developerMallsApi.getShopAuthorization(props.mallId, current.signal)
    if (!current.signal.aborted) assign('directoryUrl' in config ? config.directoryUrl : config.verificationUrl, config.credentialConfigured)
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, `加载${title}配置失败，请重试。`)
  } finally {
    if (request === current) loading.value = false
  }
}

function validationError() {
  let url: URL
  try {
    url = new URL(formUrl.value)
  } catch {
    return `请输入完整的 HTTPS ${urlLabel}。`
  }
  if (url.protocol !== 'https:' || url.username || url.password || /[?#]/.test(formUrl.value)) {
    return `请输入完整的 HTTPS ${urlLabel}，地址中不能包含登录信息、查询参数或片段。`
  }
  if (formUrl.value.length > 1024) return `${urlLabel}最多 1024 个字符。`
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
  const serviceCredential = credential.value ? { credential: credential.value } : {}

  try {
    const config = props.directory
      ? await developerMallsApi.saveShopDirectory(props.mallId, { directoryUrl: formUrl.value, ...serviceCredential }, current.signal)
      : await developerMallsApi.saveShopAuthorization(props.mallId, { verificationUrl: formUrl.value, ...serviceCredential }, current.signal)
    if (current.signal.aborted) return
    assign('directoryUrl' in config ? config.directoryUrl : config.verificationUrl, config.credentialConfigured)
    success.value = `${title}配置已保存。`
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, `保存${title}配置失败，请重试。`)
  } finally {
    if (request === current) saving.value = false
  }
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="developer-section" :aria-labelledby="panelId + '-title'">
    <div class="developer-settings">
      <div class="developer-section-copy">
        <h2 :id="panelId + '-title'">{{ title }}</h2>
        <p v-if="directory">提供已关联店铺的名称和拼团资格，供商城运营查看。</p>
        <p v-else>团一团在处理店铺业务请求前，通过此接口核对员工登录、店铺权限和拼团资格。</p>
      </div>
      <p v-if="loading" class="developer-row-meta" role="status">正在加载{{ title }}配置…</p>
      <div v-else-if="!saved" class="developer-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load">重试</Button></div>
      </div>
      <form v-else class="developer-form" :aria-busy="saving" @submit.prevent="save" @input="success = ''">
        <label class="field-label">HTTPS {{ urlLabel }}
          <input
            v-model.trim="formUrl" class="field-input technical-id" type="url" required
            maxlength="1024" autocomplete="off" spellcheck="false" :disabled="saving"
          />
        </label>
        <label class="field-label">服务凭证
          <input
            v-model="credential" class="field-input technical-id" type="password" :required="credentialRequired"
            minlength="32" maxlength="512" autocomplete="new-password" spellcheck="false"
            :disabled="saving" :aria-describedby="panelId + '-credential-help'"
          />
          <span :id="panelId + '-credential-help'" class="developer-row-meta credential-help">{{ credentialHelp }}</span>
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
