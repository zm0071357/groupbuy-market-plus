<script setup lang="ts">
import { computed, onUnmounted, reactive, ref, useId, watch } from 'vue'
import { validEmail } from '../api/email'
import { MerchantApiError } from '../api/merchant'
import { OpsApiError } from '../api/ops'

const props = defineProps<{
  email: string
  purpose: 'register' | 'login' | 'bind'
  send: (email: string) => Promise<{ retryAfterSeconds: number }>
  disabled?: boolean
}>()
const code = defineModel<string>({ required: true })
const sending = defineModel<boolean>('sending', { required: true })
const id = useId()
const sent = ref('')
const error = ref('')
const now = ref(Date.now())
const cooldowns = reactive(new Map<string, number>())
const recipient = computed(() => `${props.purpose}:${props.email}`)
const wait = computed(() => Math.max(0, Math.ceil(((cooldowns.get(recipient.value) ?? 0) - now.value) / 1000)))
let timer: ReturnType<typeof setInterval> | undefined
let active = true

watch(recipient, () => {
  code.value = ''
  error.value = ''
})

async function sendCode() {
  if (sending.value || wait.value || props.disabled) return
  error.value = ''
  const email = props.email
  if (!validEmail(email)) {
    error.value = '请输入有效的邮箱地址。'
    return
  }
  const requestRecipient = recipient.value
  sending.value = true
  try {
    const result = await props.send(email)
    if (!active) return
    if (Number.isFinite(result.retryAfterSeconds) && result.retryAfterSeconds > 0) {
      now.value = Date.now()
      cooldowns.set(requestRecipient, now.value + result.retryAfterSeconds * 1000)
      timer ??= setInterval(() => {
        now.value = Date.now()
        for (const [key, until] of cooldowns) if (until <= now.value) cooldowns.delete(key)
        if (!cooldowns.size) {
          clearInterval(timer)
          timer = undefined
        }
      }, 500)
    }
    sent.value = requestRecipient
  } catch (failure) {
    if (recipient.value === requestRecipient) {
      error.value = failure instanceof MerchantApiError || failure instanceof OpsApiError
        ? failure.message : '验证码请求失败，请稍后重试。'
    }
  } finally {
    sending.value = false
  }
}

onUnmounted(() => {
  active = false
  clearInterval(timer)
})
</script>

<template>
  <div class="login-field">
    <label :for="id" class="field-label">邮箱验证码</label>
    <div class="email-code-row">
      <input
        :id="id" v-model.trim="code" class="field-input" name="emailCode" inputmode="numeric"
        maxlength="6" pattern="[0-9]{6}" autocomplete="one-time-code" placeholder="6 位数字"
        :required="!disabled" :disabled="disabled"
      />
      <button type="button" class="button button-secondary" :disabled="disabled || sending || wait > 0" @click="sendCode">
        {{ sending ? '发送中…' : wait > 0 ? `${wait} 秒后重发` : '发送验证码' }}
      </button>
    </div>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <p v-else-if="sent === recipient" class="login-hint" role="status">验证码请求已受理，请查看邮箱。</p>
  </div>
</template>
