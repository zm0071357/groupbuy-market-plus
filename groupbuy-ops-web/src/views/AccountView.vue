<script setup lang="ts">
import { computed, ref } from 'vue'
import EmailCodeField from '../components/EmailCodeField.vue'
import { useSessionStore } from '../stores/session'
import { validEmail, validEmailCode } from '../api/email'
import { OpsApiError, ROLE_LABELS, opsApi } from '../api/ops'
import { ALL_NAVIGATION, canAccessNavigation } from '../system-navigation'

const session = useSessionStore()
const canAccessWorkbench = computed(() => Boolean(session.merchant)
  || ALL_NAVIGATION.some(link => canAccessNavigation(link, session.hasPermission)))
const email = ref('')
const code = ref('')
const sending = ref(false)
const binding = ref(false)
const error = ref('')
const bound = ref(false)
const normalizedEmail = computed(() => email.value.trim().toLowerCase())

async function bindEmail() {
  if (sending.value || binding.value || !session.operator) return
  error.value = ''
  const requestedEmail = normalizedEmail.value
  if (!validEmail(requestedEmail) || !validEmailCode(code.value)) {
    error.value = '请输入有效的邮箱地址和 6 位验证码。'
    return
  }

  const token = session.token
  binding.value = true
  try {
    await opsApi.bindEmail(requestedEmail, code.value)
    if (token === session.token && session.operator) {
      session.operator.email = requestedEmail
      bound.value = true
      code.value = ''
    }
  } catch (failure) {
    error.value = failure instanceof OpsApiError ? failure.message : '邮箱绑定失败，请稍后重试。'
  } finally {
    binding.value = false
  }
}
</script>

<template>
  <section class="account-view">
    <h1>我的账号</h1>
    <dl v-if="session.operator" class="account-details">
      <div><dt>显示名称</dt><dd>{{ session.operator.displayName }}</dd></div>
      <div><dt>用户名</dt><dd class="technical-id">{{ session.operator.username }}</dd></div>
      <div><dt>角色</dt><dd>{{ session.operator.roles.map(role => ROLE_LABELS[role] ?? role).join('、') || '—' }}</dd></div>
      <div><dt>登录邮箱</dt><dd>{{ session.operator.email || '未绑定' }}</dd></div>
    </dl>
    <dl v-else-if="session.merchant" class="account-details">
      <div><dt>用户名</dt><dd class="technical-id">{{ session.merchant.username }}</dd></div>
      <div><dt>登录邮箱</dt><dd>{{ session.merchant.email }}</dd></div>
      <div v-if="session.merchant.role === 'MALL_DEVELOPER'"><dt>账号类型</dt><dd>商城开发者</dd></div>
      <div v-else-if="session.merchant.role === 'MERCHANT'"><dt>账号类型</dt><dd>商铺联系人</dd></div>
    </dl>

    <p v-if="bound" class="account-note" role="status">邮箱绑定成功，可以使用邮箱验证码登录。</p>
    <section v-if="session.operator && !session.operator.email" class="email-binding" aria-labelledby="email-binding-title">
      <h2 id="email-binding-title">绑定登录邮箱</h2>
      <p class="login-hint">验证邮箱后，就可以使用邮箱验证码登录。</p>
      <form class="login-fields" @submit.prevent="bindEmail">
        <div class="login-field">
          <label for="binding-email" class="field-label">邮箱</label>
          <input
            id="binding-email" v-model.trim="email" type="email" class="field-input" name="email" maxlength="254"
            autocomplete="email" autocapitalize="none" spellcheck="false" placeholder="name@example.com"
            required :disabled="binding || sending"
          />
        </div>
        <EmailCodeField
          v-model="code" v-model:sending="sending" :email="normalizedEmail"
          purpose="bind" :send="opsApi.sendEmailBindingCode" :disabled="binding"
        />
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <button class="button button-primary" type="submit" :disabled="binding || sending">
          {{ binding ? '绑定中…' : '绑定邮箱' }}
        </button>
      </form>
    </section>
    <p v-if="!canAccessWorkbench" class="account-note">当前账号暂无可用的工作台功能。若需要授权，请联系管理员。</p>
  </section>
</template>
