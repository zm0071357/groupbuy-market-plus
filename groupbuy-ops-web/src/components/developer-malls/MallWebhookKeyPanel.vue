<script setup lang="ts">
import { KeyRound } from 'lucide-vue-next'
import { computed, nextTick, onMounted, ref } from 'vue'
import { developerMallsApi, type WebhookKeyStatus } from '../../api/developer-malls'
import ConfigDialog from '../config/ConfigDialog.vue'
import Button from '../ui/Button.vue'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ mallId: string }>()
const status = ref<WebhookKeyStatus>()
const busy = ref(false)
const action = ref<'generate' | 'activate' | 'save'>()
const secret = ref('')
const copied = ref(false)
const error = ref('')
const confirmed = ref(false)
const heading = ref<HTMLElement>()
const version = computed(() => status.value?.revision)
const current = computed(() => {
  if (!status.value) return '正在读取密钥状态…'
  if (status.value.activeVersion) return `当前签名版本 V${status.value.activeVersion}`
  return status.value.legacy ? '当前使用部署侧密钥' : '尚未启用签名密钥'
})
const generateLabel = computed(() => status.value?.pending ? '重新生成' : '生成回调密钥')
const title = computed(() => {
  if (action.value === 'save') return `保存回调密钥 V${version.value}`
  if (action.value === 'activate') return `启用回调密钥 V${version.value}`
  return status.value?.pending ? `替换待启用的 V${version.value}` : '生成回调密钥'
})
const description = computed(() => {
  if (action.value === 'save') return '明文仅展示这一次。将它安全保存到商城服务端，按 Base64 解码后验签。部署完成后再返回此处启用。'
  if (action.value === 'activate') return '启用后，新通知和重试都会用这个版本签名。请保留旧密钥验签，直到切换前发出的请求处理完毕。'
  return (status.value?.pending ? '原待启用密钥将作废。' : '') + '生成不会改变当前签名。请先部署到商城所有接收通知的实例。'
})

async function load() {
  busy.value = true
  error.value = ''
  try {
    status.value = await developerMallsApi.webhookStatus(props.mallId)
  } catch (failure) {
    status.value = undefined
    error.value = developerMallError(failure, '无法获取回调密钥状态，请刷新。')
  } finally {
    busy.value = false
  }
}

function close() {
  if (busy.value) return
  const saved = action.value === 'save'
  if (saved) error.value = ''
  action.value = undefined
  secret.value = ''
  confirmed.value = copied.value = false
  void nextTick(() => heading.value?.focus())
  if (saved) void load()
}

async function submit() {
  if (busy.value || !status.value?.ready) return
  const snapshot = status.value
  busy.value = true
  error.value = ''
  try {
    if (action.value === 'generate') {
      const issued = await developerMallsApi.generateWebhook(props.mallId, snapshot.revision)
      status.value = { ...snapshot, pending: true, revision: issued.version, changedAt: null }
      secret.value = issued.secret
      action.value = 'save'
      return
    }
    if (action.value !== 'activate' || !confirmed.value || !snapshot.pending) return
    await developerMallsApi.activateWebhook(props.mallId, snapshot.revision)
    await load()
  } catch (failure) {
    // 未知结果先重新读取，不能将陈旧的确认应用于其他成员新生成的版本。
    status.value = undefined
    error.value = developerMallError(failure, '无法确认操作结果，请先刷新密钥状态。')
  } finally {
    busy.value = false
    if (action.value !== 'save') close()
  }
}

async function copy() {
  try {
    await navigator.clipboard.writeText(secret.value)
    copied.value = true
    error.value = ''
  } catch {
    error.value = '无法访问剪贴板，请手动复制密钥。'
  }
}

onMounted(load)
</script>

<template>
  <section class="developer-credential" aria-labelledby="webhook-title">
    <div class="developer-section-heading">
      <div class="developer-section-copy">
        <h2 id="webhook-title" ref="heading" tabindex="-1">回调签名密钥</h2>
        <p>商城用此密钥验证团一团发送的交易通知。请与接口密钥分开保存。</p>
        <p v-if="status || busy" role="status">{{ current }}<strong v-if="status?.pending"> · V{{ version }} 待启用</strong></p>
        <p v-if="status?.changedAt">最近{{ status.pending ? '生成' : '启用' }}于 {{ new Date(status.changedAt).toLocaleString('zh-CN', { hour12: false }) }}</p>
        <p v-if="status && !status.ready">平台尚未配置回调主密钥，请联系平台运维。</p>
        <p v-if="!action && error" class="form-error" role="alert">{{ error }}</p>
      </div>
      <div v-if="status?.ready" class="developer-actions">
        <Button :variant="status.pending ? 'secondary' : 'primary'" :disabled="busy" @click="action = 'generate'">
          <KeyRound :size="16" aria-hidden="true" />{{ generateLabel }}
        </Button>
        <Button v-if="status.pending" :disabled="busy" @click="action = 'activate'">启用 V{{ version }}</Button>
      </div>
      <Button v-else-if="!busy" variant="secondary" @click="load">刷新状态</Button>
    </div>
  </section>
  <ConfigDialog v-if="action" :title="title" :description="description" :busy="busy" @close="close">
    <div class="developer-dialog-form">
      <template v-if="action === 'save'">
        <label class="field-label">回调签名密钥（Base64）
          <input class="field-input technical-id" :value="secret" readonly autocomplete="off" spellcheck="false" />
        </label>
        <p v-if="copied" class="developer-feedback" role="status">密钥已复制。</p>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <div class="developer-dialog-actions">
          <Button variant="secondary" @click="close">已保存，稍后启用</Button>
          <Button @click="copy">复制密钥</Button>
        </div>
      </template>
      <template v-else>
        <label v-if="action === 'activate'">
          <input v-model="confirmed" type="checkbox" :disabled="busy" /> 商城已部署 V{{ version }}，可验证新签名
        </label>
        <div class="developer-dialog-actions">
          <Button variant="secondary" :disabled="busy" @click="close">取消</Button>
          <Button :disabled="busy || (action === 'activate' && !confirmed)" @click="submit">
            {{ busy ? '处理中…' : action === 'activate' ? '确认启用' : '确认生成' }}
          </Button>
        </div>
      </template>
    </div>
  </ConfigDialog>
</template>
