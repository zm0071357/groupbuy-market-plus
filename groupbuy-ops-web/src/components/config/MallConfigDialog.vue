<script setup lang="ts">
import { computed, nextTick, reactive, ref } from 'vue'
import { Check, Copy, LoaderCircle } from 'lucide-vue-next'
import { OpsApiError, opsApi, type MallCredential } from '../../api/ops'
import Button from '../ui/Button.vue'
import ConfigDialog from './ConfigDialog.vue'
import type { MallAction } from './mall-actions'
import { callbackError, isUncertainWrite, mallIdError, mallNameError } from './validation'

const props = defineProps<{ action: MallAction }>()
const emit = defineEmits<{ close: []; changed: [message: string]; reconcile: [] }>()
const form = reactive({
  mallId: props.action.kind === 'register' ? '' : props.action.mall.mallId,
  name: props.action.kind === 'edit' ? props.action.mall.name : '',
  callbackUrl: props.action.kind === 'edit' ? props.action.mall.callbackUrl : '',
})
const errors = reactive({ mallId: '', name: '', callbackUrl: '' })
const busy = ref(false)
const error = ref('')
const uncertain = ref(false)
const credential = ref<MallCredential | null>(null)
const credentialField = ref<HTMLTextAreaElement | null>(null)
const copied = ref(false)
const copyNotice = ref('')
const editingProfile = computed(() => props.action.kind === 'edit' || props.action.kind === 'register')
const disabling = computed(() => props.action.kind === 'enabled' && props.action.mall.enabled)
const displayTitle = computed(() => {
  if (credential.value) return '商城凭证'
  switch (props.action.kind) {
    case 'register': return '登记商城'
    case 'edit': return '编辑配置'
    case 'enabled': return props.action.mall.enabled ? '停用商城' : '启用商城'
    case 'rotate': return '轮换凭证'
  }
})
const description = computed(() => {
  if (credential.value) return '凭证仅在本次操作中显示。请复制并安全交付给商城接入方。'
  if (props.action.kind === 'register') return '登记后商城立即启用，并生成一份接入凭证。'
  const target = `「${props.action.mall.name}」`
  if (props.action.kind === 'edit') return `修改${target}的名称和回调地址。后续商城通知将使用保存后的回调地址。`
  if (props.action.kind === 'rotate') return `为${target}签发新凭证。轮换成功后，旧凭证立即失效。`
  return disabling.value
    ? `停用${target}后，商城的接入请求将被拒绝。`
    : `启用${target}后，商城可使用有效凭证发起接入请求。`
})

function close() {
  if (uncertain.value) emit('reconcile')
  else emit('close')
}

async function reveal(value: MallCredential, message: string) {
  credential.value = value
  emit('changed', message)
  await nextTick()
  credentialField.value?.focus()
}

async function copyCredential() {
  const token = credential.value?.token
  if (!token) return
  try {
    await navigator.clipboard.writeText(token)
    copied.value = true
    copyNotice.value = '凭证已复制。'
  } catch {
    credentialField.value?.select()
    copyNotice.value = '无法自动复制，请复制已选中的凭证。'
  }
}

async function submit() {
  if (busy.value || uncertain.value || credential.value) return

  const action = props.action
  errors.mallId = action.kind === 'register' ? mallIdError(form.mallId) : ''
  errors.name = editingProfile.value ? mallNameError(form.name) : ''
  errors.callbackUrl = editingProfile.value ? callbackError(form.callbackUrl) : ''
  if (errors.mallId || errors.name || errors.callbackUrl) return

  busy.value = true
  error.value = ''
  try {
    if (action.kind === 'register') {
      await reveal(await opsApi.registerMall({
        mallId: form.mallId.trim(), name: form.name.trim(), callbackUrl: form.callbackUrl.trim(),
      }), '商城已登记。')
    } else if (action.kind === 'rotate') {
      await reveal(await opsApi.rotateMallCredential(action.mall.mallId), '商城凭证已轮换。')
    } else if (action.kind === 'edit') {
      await opsApi.updateMallProfile(action.mall.mallId, {
        name: form.name.trim(), callbackUrl: form.callbackUrl.trim(),
      })
      emit('changed', '商城配置已保存。')
      emit('close')
    } else {
      await opsApi.setMallEnabled(action.mall.mallId, !action.mall.enabled)
      emit('changed', action.mall.enabled ? '商城已停用。' : '商城已启用。')
      emit('close')
    }
  } catch (failure) {
    uncertain.value = isUncertainWrite(failure)
    error.value = uncertain.value
      ? '暂时无法确认操作结果，请关闭弹窗并刷新商城列表后核对。'
      : failure instanceof OpsApiError ? failure.message : '商城配置操作失败。'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <ConfigDialog :title="displayTitle" :description="description" :busy="busy" @close="close">
    <template v-if="credential">
      <div class="mall-field">
        <label class="field-label" for="mall-issued-token">接入凭证</label>
        <textarea
          id="mall-issued-token"
          ref="credentialField"
          :value="credential.token"
          class="field-input technical-id"
          rows="2"
          readonly
          spellcheck="false"
          autocomplete="off"
        ></textarea>
        <p v-if="copyNotice" class="copy-notice" role="status">{{ copyNotice }}</p>
      </div>
      <footer class="config-actions">
        <Button variant="secondary" @click="close">完成</Button>
        <Button @click="copyCredential">
          <Check v-if="copied" :size="16" aria-hidden="true" />
          <Copy v-else :size="16" aria-hidden="true" />
          复制凭证
        </Button>
      </footer>
    </template>
    <form v-else class="mall-form" novalidate :aria-busy="busy" @submit.prevent="submit">
      <div v-if="action.kind === 'register'" class="mall-field">
        <label class="field-label" for="mall-key">商城标识</label>
        <input
          id="mall-key" v-model="form.mallId" class="field-input" maxlength="32"
          spellcheck="false" autocomplete="off" :disabled="busy || uncertain"
          :aria-invalid="Boolean(errors.mallId)" :aria-describedby="errors.mallId ? 'mall-key-error' : undefined"
          @input="errors.mallId = ''"
        />
        <p v-if="errors.mallId" id="mall-key-error" class="form-error" role="alert">{{ errors.mallId }}</p>
      </div>
      <template v-if="editingProfile">
        <div class="mall-field">
          <label class="field-label" for="mall-name">商城名称</label>
          <input
            id="mall-name" v-model="form.name" class="field-input" maxlength="100"
            :disabled="busy || uncertain" :aria-invalid="Boolean(errors.name)"
            :aria-describedby="errors.name ? 'mall-name-error' : undefined" @input="errors.name = ''"
          />
          <p v-if="errors.name" id="mall-name-error" class="form-error" role="alert">{{ errors.name }}</p>
        </div>
        <div class="mall-field">
          <label class="field-label" for="mall-callback">HTTPS 回调地址</label>
          <input
            id="mall-callback" v-model="form.callbackUrl" type="url" class="field-input" maxlength="2048"
            :disabled="busy || uncertain" :aria-invalid="Boolean(errors.callbackUrl)"
            :aria-describedby="errors.callbackUrl ? 'mall-callback-error' : undefined" @input="errors.callbackUrl = ''"
          />
          <p v-if="errors.callbackUrl" id="mall-callback-error" class="form-error" role="alert">{{ errors.callbackUrl }}</p>
        </div>
      </template>

      <div v-if="error" class="form-error" role="alert">
        {{ error }}
        <p v-if="uncertain && (action.kind === 'register' || action.kind === 'rotate')" class="uncertain-hint">
          若操作已完成但凭证未返回，请在确认接入方可同步更新后重新轮换。
        </p>
      </div>

      <footer class="config-actions">
        <Button v-if="uncertain" variant="secondary" @click="close">关闭并刷新</Button>
        <template v-else>
          <Button variant="secondary" :disabled="busy" @click="close">取消</Button>
          <Button type="submit" :variant="disabling ? 'danger' : 'primary'" :disabled="busy">
            <LoaderCircle v-if="busy" :size="15" class="spinner" aria-hidden="true" />
            {{ busy ? '处理中…' : action.kind === 'edit' ? '保存配置' : displayTitle }}
          </Button>
        </template>
      </footer>
    </form>
  </ConfigDialog>
</template>

<style scoped>
.mall-form, .mall-field { display: grid; gap: 0.875rem; }
.mall-field { min-width: 0; gap: 0.375rem; }
.mall-field textarea { resize: vertical; }
.copy-notice { margin: 0; color: var(--muted-foreground); }
.config-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 0.625rem; margin-top: 0.5rem; }
.uncertain-hint { margin: 0.375rem 0 0; }
</style>
