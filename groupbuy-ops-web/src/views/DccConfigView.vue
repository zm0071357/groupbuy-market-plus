<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import { CircleAlert, LoaderCircle, RefreshCw, Settings2 } from 'lucide-vue-next'
import { CONFIG_PERMISSIONS, OpsApiError, opsApi, type DccConfig, type DccKey } from '../api/ops'
import ConfigDialog from '../components/config/ConfigDialog.vue'
import { dccValue, isUncertainWrite } from '../components/config/validation'
import Button from '../components/ui/Button.vue'
import { useSessionStore } from '../stores/session'

const definitions = {
  downgradeSwitch: { label: '试算降级', description: '开启后拦截拼团试算。' },
  cutRange: { label: '流量比例', description: '按用户切分可进入拼团试算的流量，范围为 0 至 100%。' },
  scBlack: { label: '结算黑名单', description: '限制名单中来源或渠道的拼团结算。' },
  paymentReportWindowSeconds: { label: '支付补报窗口', description: '售卖截止后允许商城补报支付结果的时长，各商城共用，取值为 1 至 3600 秒。' },
} satisfies Record<DccKey, { label: string; description: string }>
const keys = Object.keys(definitions) as DccKey[]

const session = useSessionStore()
const canList = computed(() => session.hasPermission(CONFIG_PERMISSIONS.dccList))
const canUpdate = computed(() => session.hasPermission(CONFIG_PERMISSIONS.dccUpdate))
const settings = ref<DccConfig[]>([])
const loading = ref(true)
const loaded = ref(false)
const listError = ref('')
const success = ref('')
const pageTitle = ref<HTMLHeadingElement | null>(null)
const active = shallowRef<DccConfig | null>(null)
const input = ref('')
const busy = ref(false)
const error = ref('')
const uncertain = ref(false)
let request: AbortController | undefined
let returnFocus: HTMLElement | null = null

const rows = computed(() => keys.flatMap((key) => {
  const current = settings.value.find(setting => setting.key === key)
  return current ? [current] : []
}))

function displayValue(setting: DccConfig) {
  if (setting.key === 'downgradeSwitch') {
    if (setting.value === '1') return '开启'
    if (setting.value === '0') return '关闭'
  }
  if (setting.key === 'cutRange' && /^[0-9]{1,3}$/.test(setting.value)) return `${setting.value}%`
  if (setting.key === 'paymentReportWindowSeconds' && /^[0-9]{1,4}$/.test(setting.value)) return `${setting.value} 秒`
  return setting.value || (setting.key === 'scBlack' ? '空名单' : '—')
}

async function loadSettings() {
  if (!canList.value) {
    loading.value = false
    return
  }
  request?.abort()
  const current = new AbortController()
  request = current
  listError.value = ''
  loading.value = true
  try {
    const values = await opsApi.listDcc(current.signal)
    if (current.signal.aborted) return
    settings.value = values
    loaded.value = true
  } catch (failure) {
    if (current.signal.aborted) return
    if (failure instanceof OpsApiError && (failure.status === 401 || failure.status === 403)) {
      settings.value = []
      loaded.value = false
    }
    listError.value = failure instanceof OpsApiError ? failure.message : '加载全局配置失败，请重试。'
  } finally {
    if (request === current) loading.value = false
  }
}

function openSetting(setting: DccConfig, event: MouseEvent) {
  returnFocus = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  active.value = setting
  input.value = setting.value
  success.value = ''
  error.value = ''
  uncertain.value = false
}

function closeSetting() {
  active.value = null
  const target = returnFocus
  returnFocus = null
  if (uncertain.value) void loadSettings()
  void nextTick(() => {
    if (target?.isConnected && !target.matches(':disabled')) target.focus()
    else pageTitle.value?.focus()
  })
}

async function saveSetting() {
  const setting = active.value
  if (!setting || busy.value || uncertain.value || !canUpdate.value) return
  error.value = ''
  let value: string
  try {
    value = dccValue(setting.key, input.value)
  } catch (failure) {
    error.value = failure instanceof Error ? failure.message : '参数值不合法。'
    return
  }

  busy.value = true
  try {
    const updated = await opsApi.updateDcc(setting.key, value)
    settings.value = settings.value.map(item => item.key === updated.key ? updated : item)
    success.value = `已保存「${definitions[updated.key].label}」并发送更新。各实例生效时间可能不同。`
    closeSetting()
  } catch (failure) {
    uncertain.value = isUncertainWrite(failure)
    if (failure instanceof OpsApiError && failure.code === 'E1007') {
      error.value = failure.message
    } else {
      error.value = uncertain.value
        ? '暂时无法确认保存结果，请关闭弹窗并刷新配置后核对。'
        : failure instanceof OpsApiError ? failure.message : '保存配置失败。'
    }
  } finally {
    busy.value = false
  }
}

onMounted(() => void loadSettings())
onUnmounted(() => request?.abort())
watch(canList, (allowed) => {
  if (allowed) void loadSettings()
  else {
    request?.abort()
    settings.value = []
    active.value = null
    loading.value = false
    loaded.value = false
  }
})
</script>

<template>
  <section class="dcc-view" aria-labelledby="dcc-heading">
    <header class="dcc-heading">
      <div>
        <h1 id="dcc-heading" ref="pageTitle" tabindex="-1">全局 DCC</h1>
        <p>查看影响整个拼团服务的运行参数。</p>
      </div>
      <Button v-if="canList" variant="secondary" :disabled="loading" @click="loadSettings">
        <RefreshCw :size="15" :class="{ spinner: loading }" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <p v-if="success" class="dcc-success" role="status">{{ success }}</p>
    <div v-if="!canList" class="dcc-panel dcc-state">
      <CircleAlert :size="22" aria-hidden="true" /><p>当前账号无权查看全局配置</p>
    </div>
    <div v-else class="dcc-panel" :aria-busy="loading">
      <div v-if="listError && loaded" class="dcc-notice form-error" role="alert">
        <span>{{ listError }}</span><Button variant="secondary" :disabled="loading" @click="loadSettings">重试</Button>
      </div>
      <div v-if="!loaded && loading" class="dcc-state" role="status">
        <LoaderCircle :size="21" class="spinner" aria-hidden="true" /><p>正在加载全局配置</p>
      </div>
      <div v-else-if="!loaded && listError" class="dcc-state">
        <CircleAlert :size="22" aria-hidden="true" /><p>无法加载全局配置</p>
        <span role="alert">{{ listError }}</span>
        <Button variant="secondary" @click="loadSettings">重试</Button>
      </div>
      <template v-else-if="loaded">
        <table v-if="rows.length" class="dcc-table">
          <caption class="sr-only">拼团服务全局配置</caption>
          <colgroup><col class="dcc-key-col" /><col /><col v-if="canUpdate" class="dcc-action-col" /></colgroup>
          <thead>
            <tr>
              <th scope="col">参数</th><th scope="col">已保存值</th>
              <th v-if="canUpdate" scope="col" class="dcc-operation">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="setting in rows" :key="setting.key">
              <th scope="row">
                <span class="dcc-label">{{ definitions[setting.key].label }}</span>
                <code class="dcc-key technical-id">{{ setting.key }}</code>
                <span class="dcc-description">{{ definitions[setting.key].description }}</span>
              </th>
              <td><span class="mobile-value-label">已保存值</span><span class="dcc-value">{{ displayValue(setting) }}</span></td>
              <td v-if="canUpdate" class="dcc-operation">
                <Button
                  variant="secondary" :disabled="loading" :aria-label="`修改${definitions[setting.key].label}`"
                  @click="openSetting(setting, $event)"
                >
                  修改
                </Button>
              </td>
            </tr>
          </tbody>
        </table>
        <div v-else class="dcc-state" role="status">
          <Settings2 :size="22" aria-hidden="true" /><p>暂无全局配置</p>
        </div>
      </template>
    </div>

    <ConfigDialog
      v-if="active"
      :title="`修改${definitions[active.key].label}`"
      :description="definitions[active.key].description"
      :busy="busy"
      @close="closeSetting"
    >
      <form class="dcc-form" :aria-busy="busy" novalidate @submit.prevent="saveSetting">
        <div class="dcc-field">
          <label for="dcc-value" class="field-label">{{ definitions[active.key].label }}</label>
          <select
            v-if="active.key === 'downgradeSwitch'" id="dcc-value" v-model="input" class="field-input"
            :disabled="busy || uncertain" :aria-invalid="Boolean(error)"
            :aria-describedby="error ? 'dcc-value-error' : 'dcc-value-note'"
            @change="error = ''"
          >
            <option value="0">关闭</option><option value="1">开启</option>
          </select>
          <input
            v-else-if="active.key === 'cutRange' || active.key === 'paymentReportWindowSeconds'"
            id="dcc-value" v-model="input" type="text" inputmode="numeric" class="field-input"
            :maxlength="active.key === 'cutRange' ? 3 : 4" :disabled="busy || uncertain" :aria-invalid="Boolean(error)"
            :aria-describedby="error ? 'dcc-value-error' : 'dcc-value-note'"
            @input="error = ''"
          />
          <textarea
            v-else id="dcc-value" v-model="input" class="field-input technical-id" maxlength="1024" rows="3"
            spellcheck="false" :disabled="busy || uncertain" :aria-invalid="Boolean(error)"
            :aria-describedby="error ? 'dcc-value-error' : 'dcc-value-note'"
            @input="error = ''"
          ></textarea>
          <p id="dcc-value-note" class="dcc-field-note">
            保存时会发送全局刷新通知。同一个值也可再次发送。<template v-if="active.key === 'scBlack'">使用英文逗号分隔，例如 s02,c02，留空可清空名单。</template>
          </p>
        </div>
        <p v-if="error" id="dcc-value-error" class="form-error" role="alert">{{ error }}</p>
        <footer class="dcc-actions">
          <Button v-if="uncertain" variant="secondary" @click="closeSetting">关闭并刷新</Button>
          <template v-else>
            <Button variant="secondary" :disabled="busy" @click="closeSetting">取消</Button>
            <Button type="submit" :disabled="busy">
              <LoaderCircle v-if="busy" :size="15" class="spinner" aria-hidden="true" />
              {{ busy ? '保存中…' : '保存配置' }}
            </Button>
          </template>
        </footer>
      </form>
    </ConfigDialog>
  </section>
</template>

<style scoped>
.dcc-view { max-width: 84rem; margin-inline: auto; padding: clamp(1.125rem, 3.3vw, 2.75rem); }
.dcc-heading { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 1rem; margin-bottom: 1.5rem; }
.dcc-heading h1 { margin: 0; font-size: 24px; font-weight: 680; letter-spacing: -.02em; line-height: 1.3; }
.dcc-heading p { margin: .375rem 0 0; color: var(--muted-foreground); line-height: 1.5; }
.dcc-panel { min-width: 0; border: 1px solid var(--border); border-radius: .75rem; background: var(--sheet); }
.dcc-state { display: grid; min-height: 12rem; align-content: center; justify-items: center; gap: .5rem; padding: 1.25rem; text-align: center; color: var(--muted-foreground); }
.dcc-state p { margin: 0; color: var(--foreground); font-weight: 600; }
.dcc-state span { overflow-wrap: anywhere; }
.dcc-state .button { margin-top: .5rem; }
.dcc-success { margin: 0 0 1rem; color: var(--positive); }
.dcc-notice { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem; margin: 1rem; }
.dcc-table { width: 100%; table-layout: fixed; border-collapse: collapse; text-align: start; }
.dcc-key-col { width: 55%; }
.dcc-action-col { width: 6rem; }
.dcc-table th, .dcc-table td { min-width: 0; padding: .75rem .95rem; text-align: start; vertical-align: top; }
.dcc-table thead th { color: var(--muted-foreground); font-size: .875rem; font-weight: 550; }
.dcc-table tbody :is(th, td) { border-top: 1px solid var(--rule); }
.dcc-label, .dcc-key, .dcc-description, .dcc-value { display: block; }
.dcc-label { font-weight: 600; }
.dcc-key, .dcc-description, .dcc-field-note { color: var(--muted-foreground); font-size: .875rem; font-weight: 400; }
.dcc-description { margin-top: .25rem; }
.dcc-key { overflow-wrap: anywhere; }
.dcc-value { overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.dcc-operation { text-align: end !important; }
.mobile-value-label { display: none; }
.dcc-form, .dcc-field { display: grid; gap: .875rem; }
.dcc-field { min-width: 0; gap: .375rem; }
.dcc-field textarea { resize: vertical; }
.dcc-field-note { margin: 0; }
.dcc-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: .625rem; margin-top: .25rem; }
@media (max-width: 650px) {
  .dcc-table, .dcc-table tbody { display: block; }
  .dcc-table colgroup, .dcc-table thead { display: none; }
  .dcc-table tbody tr { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: .5rem; padding: .75rem .875rem; }
  .dcc-table tbody tr + tr { border-top: 1px solid var(--rule); }
  .dcc-table tbody :is(th, td) { border: 0; padding: 0; }
  .dcc-table tbody th { grid-column: 1; grid-row: 1; }
  .dcc-table tbody td:nth-child(2) { grid-column: 1 / -1; grid-row: 2; }
  .dcc-table tbody td:nth-child(3) { grid-column: 2; grid-row: 1; }
  .mobile-value-label { display: block; font-size: .8125rem; color: var(--muted-foreground); }
}
</style>
