<script setup lang="ts">
import { computed, onUnmounted, ref, shallowRef, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ArrowLeft, CircleAlert, LoaderCircle } from 'lucide-vue-next'
import { CONFIG_PERMISSIONS, OpsApiError, opsApi, type MallConfig, type MallNotification } from '../api/ops'
import { internalMallServicesApi } from '../api/mall-services'
import MallServicesPanels from '../components/developer-malls/MallServicesPanels.vue'
import { callbackError, isUncertainWrite, mallIdError } from '../components/config/validation'
import Button from '../components/ui/Button.vue'
import { useSessionStore } from '../stores/session'
import '../components/developer-malls/developer-malls.css'

const route = useRoute()
const session = useSessionStore()
const mallId = computed(() => String(route.params.mallId))
const allowed = computed(() => session.hasPermission(CONFIG_PERMISSIONS.mallList)
  && session.hasPermission(CONFIG_PERMISSIONS.mallUpdate))
const mall = shallowRef<MallConfig | null>(null)
const notifyType = ref<MallNotification['notifyType']>('HTTP')
const callbackUrl = ref('')
const loading = ref(true)
const saving = ref(false)
const loadError = ref('')
const saveError = ref('')
const addressError = ref('')
const success = ref('')
const uncertain = ref(false)
let request: AbortController | undefined

const routePrefix = computed(() => `mall.${mallId.value}`)
const routeEvents = [
  { label: '成团', suffix: 'team.completed' },
  { label: '超时', suffix: 'team.timeout' },
  { label: '余单关单', suffix: 'order.close-required' },
]

async function loadMall(keepServices = false) {
  request?.abort()
  const current = new AbortController()
  request = current
  if (!keepServices) mall.value = null
  loading.value = false
  loadError.value = ''
  saveError.value = ''
  addressError.value = ''
  saving.value = false
  uncertain.value = false
  if (!allowed.value) {
    loadError.value = '当前账号无权设置商城通知。'
    return
  }
  if (mallIdError(mallId.value)) {
    loadError.value = '商城标识无效。'
    return
  }

  loading.value = true
  try {
    const result = await opsApi.getInternalMall(mallId.value, current.signal)
    if (current.signal.aborted) return
    mall.value = result
    notifyType.value = result.notifyType ?? 'HTTP'
    callbackUrl.value = result.callbackUrl ?? ''
  } catch (failure) {
    if (current.signal.aborted) return
    loadError.value = failure instanceof OpsApiError ? failure.message : '无法加载商城接入配置，请重试。'
  } finally {
    if (request === current) loading.value = false
  }
}

async function saveNotification() {
  if (!mall.value || !allowed.value || saving.value || uncertain.value) return
  addressError.value = notifyType.value === 'HTTP' ? callbackError(callbackUrl.value) : ''
  if (addressError.value) return

  const current = request
  const notification: MallNotification = notifyType.value === 'MQ'
    ? { notifyType: 'MQ' }
    : { notifyType: 'HTTP', callbackUrl: callbackUrl.value.trim() }
  saving.value = true
  saveError.value = ''
  success.value = ''
  try {
    await opsApi.updateMallNotification(mall.value.mallId, notification)
    if (request !== current || current?.signal.aborted) return
    success.value = '接入配置已保存。'
    await loadMall(true)
  } catch (failure) {
    if (request !== current || current?.signal.aborted) return
    uncertain.value = isUncertainWrite(failure)
    saveError.value = uncertain.value ? '暂时无法确认保存结果，请刷新配置后核对。'
      : failure instanceof OpsApiError ? failure.message : '保存接入配置失败。'
  } finally {
    if (request === current) saving.value = false
  }
}

watch([mallId, allowed], () => {
  success.value = ''
  void loadMall()
}, { immediate: true })
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="notification-view" aria-labelledby="notification-heading">
    <RouterLink :to="{ name: 'malls' }" class="back-link">
      <ArrowLeft :size="16" aria-hidden="true" /> 返回体系内商城
    </RouterLink>
    <header class="notification-heading">
      <h1 id="notification-heading">接入配置</h1>
      <p v-if="mall" class="mall-label">
        <span>{{ mall.name }}</span> <code class="technical-id">{{ mall.mallId }}</code>
      </p>
    </header>
    <h2 v-if="mall" class="connection-section-title">交易通知</h2>
    <p v-if="success" class="save-success" role="status">{{ success }}</p>
    <div v-if="loading" class="notification-panel notification-state" role="status">
      <LoaderCircle :size="18" class="spinner" aria-hidden="true" /> 正在加载接入配置
    </div>
    <div v-else-if="loadError" class="notification-panel notification-state">
      <p role="alert"><CircleAlert :size="18" aria-hidden="true" /> {{ loadError }}</p>
      <Button v-if="allowed && !mallIdError(mallId)" variant="secondary" @click="loadMall(Boolean(mall))">重试</Button>
    </div>
    <form v-else-if="mall" class="notification-panel notification-form" novalidate :aria-busy="saving"
      @submit.prevent="saveNotification">
      <fieldset class="delivery-options" :disabled="saving || uncertain">
        <legend class="field-label">通知方式</legend>
        <p v-if="mall.notifyType === 'HTTP' && !mall.callbackUrl" class="form-hint">
          配置交易通知后，商城才能发起新开团。
        </p>
        <div class="delivery-choices">
          <label><input v-model="notifyType" type="radio" name="mall-delivery" value="HTTP" @change="addressError = ''" /> HTTPS</label>
          <label><input v-model="notifyType" type="radio" name="mall-delivery" value="MQ" @change="addressError = ''" /> MQ</label>
        </div>
      </fieldset>
      <div v-if="notifyType === 'MQ'" class="delivery-routing">
        <dl>
          <div><dt>共享交换机</dt><dd>{{ mall.mqRoutingKey === `${routePrefix}.#` && mall.mqExchange ? mall.mqExchange : '由平台统一配置' }}</dd></div>
          <div><dt>订阅全部交易通知</dt><dd><code class="technical-id">{{ routePrefix }}.#</code></dd></div>
        </dl>
        <details>
          <summary>查看各事件路由键</summary>
          <dl>
            <div v-for="event in routeEvents" :key="event.suffix">
              <dt>{{ event.label }}</dt><dd><code class="technical-id">{{ routePrefix }}.{{ event.suffix }}</code></dd>
            </div>
          </dl>
        </details>
      </div>
      <div v-else class="callback-field">
        <label class="field-label" for="mall-callback">HTTPS 回调地址</label>
        <input id="mall-callback" v-model="callbackUrl" type="url" class="field-input" maxlength="2048"
          :disabled="saving || uncertain" :aria-invalid="Boolean(addressError)"
          :aria-describedby="addressError ? 'mall-callback-error' : undefined" @input="addressError = ''" />
        <p v-if="addressError" id="mall-callback-error" class="form-error" role="alert">{{ addressError }}</p>
      </div>
      <p v-if="saveError" class="form-error" role="alert">{{ saveError }}</p>
      <footer class="notification-actions">
        <Button v-if="uncertain" variant="secondary" @click="loadMall(Boolean(mall))">刷新配置</Button>
        <Button v-else type="submit" :disabled="saving">
          <LoaderCircle v-if="saving" :size="15" class="spinner" aria-hidden="true" />
          {{ saving ? '保存中…' : '保存配置' }}
        </Button>
      </footer>
    </form>
    <section v-if="mall" id="mall-service-interfaces" aria-labelledby="mall-services-heading" class="mall-services">
      <header class="mall-services-header">
        <h2 id="mall-services-heading" class="connection-section-title">商城服务接口</h2>
        <p>按业务需要配置团一团调用的商城 HTTPS 接口。</p>
      </header>
      <MallServicesPanels :key="mall.mallId" :mall-id="mall.mallId" :api="internalMallServicesApi" title-tag="h3" />
    </section>
  </section>
</template>

<style scoped>
.notification-view { max-width: 84rem; margin-inline: auto; padding: clamp(1.125rem, 3.3vw, 2.75rem); }
.back-link { display: inline-flex; align-items: center; gap: .375rem; min-height: 2.25rem; color: var(--muted-foreground); }
.back-link:hover { color: var(--primary); }
.notification-heading { margin: .625rem 0 1.5rem; }
.notification-heading h1 { margin: 0; font-size: 24px; font-weight: 680; letter-spacing: -.02em; line-height: 1.3; }
.mall-label { display: flex; flex-wrap: wrap; align-items: baseline; gap: .25rem .625rem; margin: .5rem 0 0; overflow-wrap: anywhere; }
.mall-label code, .form-hint { color: var(--muted-foreground); }
.save-success { margin: 0 0 1rem; color: var(--positive); }
.notification-panel { max-width: 38rem; border: 1px solid var(--border); border-radius: .75rem; background: var(--sheet); padding: clamp(1rem, 3vw, 1.5rem); }
.notification-state, .notification-state p { display: flex; align-items: center; flex-wrap: wrap; gap: .5rem; }
.notification-state p, .form-hint { margin: 0; }
.notification-form { display: grid; gap: 1.125rem; }
.delivery-options { min-width: 0; margin: 0; padding: 0; border: 0; }
.form-hint { margin-top: .375rem; font-size: .875rem; }
.delivery-choices { display: flex; flex-wrap: wrap; gap: 1.25rem; margin-top: .375rem; }
.delivery-choices label { display: inline-flex; align-items: center; gap: .375rem; min-height: 2.25rem; }
.delivery-choices input { accent-color: var(--primary); }
.delivery-routing { border-top: 1px solid var(--rule); padding-top: .875rem; font-size: .875rem; }
.delivery-routing dl { display: grid; gap: .375rem; margin: 0; }
.delivery-routing dl div { display: grid; grid-template-columns: minmax(7.25rem, max-content) minmax(0, 1fr); gap: .625rem; }
.delivery-routing dt, .delivery-routing summary { color: var(--muted-foreground); }
.delivery-routing dd { margin: 0; overflow-wrap: anywhere; }
.delivery-routing details { margin-top: .375rem; }
.delivery-routing summary { width: fit-content; cursor: pointer; }
.delivery-routing details dl { margin-top: .375rem; }
.callback-field { display: grid; gap: .375rem; }
.notification-actions { display: flex; justify-content: flex-end; }
.connection-section-title { margin: 0 0 .75rem; font-size: 1.125rem; font-weight: 650; line-height: 1.45; }
.mall-services { display: grid; gap: 1rem; margin-top: 2rem; }
.mall-services-header .connection-section-title { margin-bottom: .375rem; }
.mall-services-header p { margin: 0; color: var(--muted-foreground); }
.mall-services :deep(h3) { margin: 0; font-size: 1rem; font-weight: 650; line-height: 1.5; }
@media (max-width: 640px) {
  .back-link, .delivery-choices label { min-height: 2.75rem; }
}
</style>
