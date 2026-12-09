<script setup lang="ts">
import { ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ArrowRight } from 'lucide-vue-next'
import { errorMessage, merchantApi } from '../api/merchant'

const props = defineProps<{ email: string; username: string; signedIn: boolean; redirect?: string }>()
const password = ref('')
const error = ref('')
const sent = ref(false)
const busy = ref(false)

async function resendNotice() {
  if (busy.value || !password.value) return
  busy.value = true
  error.value = ''
  sent.value = false
  try {
    await merchantApi.resendRegistrationNotice(props.email, password.value)
    sent.value = true
  } catch (failure) {
    error.value = errorMessage(failure, '邮件重发失败，请稍后重试。')
  } finally {
    password.value = ''
    busy.value = false
  }
}
</script>

<template>
  <div class="registration-success">
    <dl class="registration-username">
      <dt>登录用户名</dt>
      <dd class="technical-id">{{ username }}</dd>
    </dl>
    <p class="login-hint">请妥善保存用户名，登录时可搭配你设置的密码使用。</p>
    <RouterLink
      class="button button-primary login-submit"
      :to="{ name: signedIn ? 'home' : 'login', query: redirect ? { redirect } : {} }"
    >
      {{ signedIn ? '进入开放平台' : '去登录' }} <ArrowRight :size="17" aria-hidden="true" />
    </RouterLink>
    <details class="registration-resend">
      <summary>没收到用户名邮件？</summary>
      <form class="login-field" @submit.prevent="resendNotice">
        <label for="registration-resend-password" class="field-label">登录密码</label>
        <input
          id="registration-resend-password" v-model="password" class="field-input" type="password"
          name="password" autocomplete="current-password" maxlength="72" required :disabled="busy"
        />
        <button type="submit" class="button button-secondary" :disabled="busy || !password">
          {{ busy ? '正在请求重发…' : '重发用户名邮件' }}
        </button>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="sent" class="login-hint" role="status">邮件重发请求已受理，请查看邮箱。</p>
      </form>
    </details>
  </div>
</template>
