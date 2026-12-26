<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref } from 'vue'
import { ChevronRight } from 'lucide-vue-next'
import { standardSetupApi } from '../../api/mall-services'
import ConfigDialog from '../config/ConfigDialog.vue'
import Button from '../ui/Button.vue'
import { developerMallError } from './useCursorPage'
import { buildDraft, credentialError, standardAddresses, standardServices, type StandardSnapshot } from './standard-endpoints'

const props = defineProps<{ mallId: string }>()
const emit = defineEmits<{ saved: [] }>()
const open = ref(false)
const busy = ref(false)
const base = ref('')
const customer = ref(false)
const global = ref(false)
const enabled = ref<Record<string, boolean>>({})
const replace = ref<Record<string, boolean>>({})
const tokens = ref<Record<string, string>>({})
const current = ref<StandardSnapshot>()
const preview = ref<StandardSnapshot>()
const template = ref('')
const copied = ref(false)
const error = ref('')
const trigger = ref<HTMLElement>()
const focus = ref<HTMLElement>()
let controller: AbortController | undefined
const addresses = computed(() => standardAddresses(base.value))
const selected = computed(() => standardServices.filter(e => customer.value || e.id !== 'customer-eligibility'))
const draft = computed(() => current.value && buildDraft(current.value, base.value, customer.value, global.value, enabled.value, replace.value))
const required = computed(() => Object.entries(draft.value?.endpoints ?? {}).filter(([,v]) => v.credentialAction === 'REPLACE').map(([k]) => k))
const issueLabels: Record<string,string> = {
  URL_NOT_ALLOWED: '地址尚未获准，请联系平台运维登记此完整地址。',
  INVALID_URL: '地址格式或长度不符合要求。',
  CREDENTIAL_REQUIRED: '新地址需要填写服务凭证。',
  GLOBAL_CREDENTIAL_MISSING: '原有用户资格查询缺少凭证，请勾选并配置，或暂不开启全局认证。',
}

function reset() {
  tokens.value = {}
  error.value = ''
  preview.value = undefined
  copied.value = false
}
function close() {
  if (busy.value) return
  controller?.abort()
  open.value = false
  reset()
  template.value = base.value = ''
  customer.value = global.value = false
  current.value = undefined
  enabled.value = {}
  replace.value = {}
  void nextTick(() => trigger.value?.focus())
}
async function start(event: MouseEvent) {
  trigger.value = event.currentTarget as HTMLElement
  open.value = true
  await refresh()
}
async function refresh(message = '') {
  controller?.abort()
  controller = new AbortController()
  const signal = controller.signal
  reset()
  current.value = undefined
  busy.value = true
  try {
    const data = await standardSetupApi.snapshot(props.mallId,signal)
    if (signal.aborted) return
    current.value = data
    enabled.value = Object.fromEntries(data.items.map(item => [item.endpoint,item.bearerEnabled]))
    replace.value = {}
    global.value = data.globalEnabled
    error.value = message
  } catch (failure) {
    if (!signal.aborted) error.value = developerMallError(failure,'读取当前配置失败，请稍后重试。')
  } finally { if (!signal.aborted) busy.value = false }
}
async function submit() {
  if (busy.value || !draft.value || !controller || template.value) return
  const signal = controller.signal
  const saving = Boolean(preview.value)
  if (saving && !preview.value?.canApply) return
  if (saving && required.value.some(key => credentialError(tokens.value[key]))) {
    error.value = '请检查各接口的服务凭证。'
    return
  }
  busy.value = true
  error.value = ''
  try {
    if (!saving) {
      const data = await standardSetupApi.preview(props.mallId,draft.value,signal)
      if (!signal.aborted) preview.value = data
    } else {
      const credentials = Object.fromEntries(required.value.map(key => [key, tokens.value[key]]))
      const result = await standardSetupApi.apply(props.mallId,{ ...draft.value, credentials },signal)
      if (signal.aborted) return
      reset()
      template.value = result.template || ''
      emit('saved')
      if (!template.value) await refresh('已保存，请核对最新配置。')
    }
    await nextTick()
    focus.value?.focus({ preventScroll: true })
    focus.value?.closest('[role="dialog"]')?.scrollTo({ top: 0 })
  } catch (failure) {
    if (signal.aborted) return
    const reason = developerMallError(failure,'无法确认操作结果。')
    if (saving) emit('saved')
    await refresh(reason + ' 请核对最新配置，重新预览后再保存。')
  } finally { if (!signal.aborted) busy.value = false }
}
async function copyTemplate() {
  try { await navigator.clipboard.writeText(template.value); copied.value = true; error.value = '' }
  catch { error.value = '无法访问剪贴板，请手动复制模板。' }
}
onUnmounted(() => { controller?.abort(); tokens.value = {} })
</script>

<template>
  <section class="developer-section" aria-labelledby="standard-title">
    <div class="developer-section-heading">
      <div class="developer-section-copy">
        <h2 id="standard-title">SDK 标准配置</h2>
        <p>填写一个基础地址，批量配置商城服务。使用自定义路径时，可继续逐项设置。</p>
      </div>
      <Button variant="secondary" @click="start">使用标准路径 <ChevronRight :size="16" aria-hidden="true" /></Button>
    </div>
  </section>
  <ConfigDialog v-if="open" :busy="busy" @close="close"
    :title="template ? '配置已保存' : preview ? '核对接口变更' : '使用标准路径'"
    :description="template ? '将模板复制到商城服务端，替换环境变量并验证实际调用。模板不含密钥。' : preview ? '本次仅检查配置规则，尚未向商城发送请求。请确认以下变更。' : '预览不会修改配置。服务地址须由平台批准后才能保存。'">
    <form class="developer-dialog-form setup" @submit.prevent="submit">
      <div ref="focus" tabindex="-1" class="setup-content">
        <template v-if="template">
          <textarea aria-label="商城 SDK 配置模板" readonly spellcheck="false" :value="template" class="field-input technical-id" />
          <p v-if="copied" role="status" class="developer-feedback">模板已复制。</p>
        </template>
        <template v-else-if="preview">
          <div v-for="item in preview.items" :key="item.endpoint" class="endpoint">
            <strong>{{ standardServices.find(e => e.id === item.endpoint)?.label }}</strong>
            <span class="state">{{ item.credentialAction === 'KEEP' ? '保持原配置' : item.currentUrl === item.proposedUrl ? '沿用地址' : item.currentUrl ? '更换地址' : '新增地址' }}</span>
            <p v-if="item.currentUrl && item.currentUrl !== item.proposedUrl">原地址 {{ item.currentUrl }}</p>
            <code v-if="item.proposedUrl">{{ item.proposedUrl }}</code>
            <p v-if="item.credentialAction !== 'KEEP'">{{ item.effectiveBearer ? '已启用 Bearer' : '未启用 Bearer' }}{{ item.currentUrl !== item.proposedUrl && item.credentialConfigured ? '，原凭证将清除' : '' }}</p>
            <p v-for="issue in item.issues" :key="issue" class="form-error">{{ issueLabels[issue] || '请检查此项配置。' }}</p>
            <label v-if="preview.canApply && required.includes(item.endpoint)" class="field-label">
              新服务凭证
              <input v-model="tokens[item.endpoint]" type="password" class="field-input" required minlength="32" maxlength="512"
                :aria-label="item.endpoint + ' 服务凭证'" autocomplete="new-password" :disabled="busy" />
              <span v-if="tokens[item.endpoint] && credentialError(tokens[item.endpoint])" class="form-error">{{ credentialError(tokens[item.endpoint]) }}</span>
            </label>
          </div>
          <div class="endpoint">
            <strong>交易通知</strong><code>{{ preview.suggestedCallbackUrl }}</code>
            <p>由 SDK 在新开团时携带。已有团继续使用原地址。</p>
          </div>
        </template>
        <template v-else-if="current">
          <label class="field-label">商城服务基础地址
            <input v-model.trim="base" class="field-input" placeholder="https://api.example.com/groupbuy" type="url"
              maxlength="1024" required :disabled="busy" autocomplete="off" />
          </label>
          <p v-if="base && !addresses" class="form-error">请填写有效的 HTTPS 基础地址，检查路径和长度。</p>
          <label><input v-model="customer" type="checkbox" :disabled="busy" /> 同时配置用户资格查询</label>
          <label><input v-model="global" type="checkbox" :disabled="busy || current.globalEnabled" /> 全局开启 Bearer 认证</label>
          <p>全局开启时，每项服务都需要独立凭证。未选择的用户资格查询保留原配置。</p>
          <div v-for="service in selected" :key="service.id" class="endpoint">
            <strong>{{ service.label }}</strong>
            <code>{{ addresses?.[service.id] ?? service.path }}</code>
            <div class="developer-actions">
              <label><input :aria-label="service.label + '单项 Bearer'" v-model="enabled[service.id]" type="checkbox" :disabled="busy || global" /> 单项 Bearer</label>
              <label v-if="!required.includes(service.id) || replace[service.id]"><input v-model="replace[service.id]" :aria-label="service.label + '更新凭证'" type="checkbox" :disabled="busy" /> 更新凭证</label>
              <span v-else>下一步填写新凭证</span>
            </div>
          </div>
        </template>
        <p v-else-if="busy" role="status">正在读取商城配置…</p>
      </div>
      <p v-if="error" role="alert" class="form-error">{{ error }}</p>
      <div class="developer-dialog-actions">
        <template v-if="template">
          <Button variant="secondary" @click="close">完成</Button>
          <Button @click="copyTemplate">复制模板</Button>
        </template>
        <template v-else>
          <Button v-if="preview" variant="secondary" :disabled="busy" @click="reset">上一步</Button>
          <Button v-else variant="secondary" :disabled="busy" @click="close">取消</Button>
          <Button v-if="current" type="submit" :disabled="busy || !draft || (preview && !preview.canApply)">
            {{ busy ? '处理中…' : preview ? '确认保存' : '预览变更' }}
          </Button>
          <Button v-else :disabled="busy" @click="refresh()">重新读取</Button>
        </template>
      </div>
    </form>
  </ConfigDialog>
</template>

<style scoped>
.setup-content { display: grid; gap: .75rem; min-width: 0; outline: none; }
.setup-content, .endpoint { grid-template-columns: minmax(0, 1fr); }
.setup label:not(.field-label) { display: inline-flex; align-items: center; gap: .45rem; min-height: 2rem; }
.setup input[type=checkbox] { accent-color: var(--primary); }
.setup .endpoint { display: grid; gap: .375rem; border-top: 1px solid var(--rule); padding-top: .75rem; }
.setup code, .setup p:not(.form-error), .setup .state, .setup span { font-size: .84rem; overflow-wrap: anywhere; }
.setup code, .setup p:not(.form-error), .setup .state { color: var(--muted-foreground); }
.setup .developer-actions { gap: 1.25rem; }
.setup textarea { width: 100%; height: 18rem; resize: vertical; white-space: pre; font-size: .8125rem; }
.setup .developer-dialog-actions { position: sticky; bottom: -1.5rem; padding-block: .75rem; background: var(--sheet); border-top: 1px solid var(--rule); }
@media (max-width: 600px) {
  .setup .developer-dialog-actions { bottom: -1.25rem; }
  .setup label:not(.field-label) { min-height: 44px; }
}
</style>
