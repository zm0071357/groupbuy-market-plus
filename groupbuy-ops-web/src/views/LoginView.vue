<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ArrowRight, Eye, EyeOff, LoaderCircle } from 'lucide-vue-next'
import { TabsContent, TabsList, TabsRoot, TabsTrigger } from 'reka-ui'
import BrandMark from '../components/BrandMark.vue'
import EmailCodeField from '../components/EmailCodeField.vue'
import LoginGroupIllustration from '../components/LoginGroupIllustration.vue'
import RegistrationSuccess from '../components/RegistrationSuccess.vue'
import Button from '../components/ui/Button.vue'
import { useSessionStore } from '../stores/session'
import { validEmail, validEmailCode } from '../api/email'
import { MerchantApiError, merchantApi } from '../api/merchant'
import { OpsApiError, platformApi } from '../api/ops'

const router = useRouter()
const route = useRoute()
const session = useSessionStore()
const registering = computed(() => route.name === 'register')
const redirect = computed(() => typeof route.query.redirect === 'string' ? route.query.redirect : undefined)
const query = computed(() => redirect.value ? { redirect: redirect.value } : {})
const method = ref(route.query.registered === '1' ? 'email' : 'password')
const username = ref('')
const email = ref('')
const code = ref('')
const password = ref('')
const revealed = ref(false)
const sending = ref(false)
const busy = ref(false)
const error = ref('')
const heading = ref<HTMLElement | null>(null)
const registered = ref<{ username: string; email: string } | null>(null)
const normalizedEmail = computed(() => email.value.trim().toLowerCase())
const needsEmail = computed(() => registering.value || method.value === 'email')
const needsPassword = computed(() => registering.value || method.value === 'password')
const title = computed(() => registered.value ? '注册成功' : registering.value ? '商城开发者注册' : '登录')

function showRegistered(newUsername: string, newEmail: string) {
  registered.value = { username: newUsername, email: newEmail }
  password.value = ''
  code.value = ''
  void nextTick(() => heading.value?.focus())
}

function registrationUsername(data: unknown) {
  if (typeof data !== 'object' || data === null || !('username' in data)) return null
  return typeof data.username === 'string' && /^[0-9]{8}$/.test(data.username) ? data.username : null
}

async function register() {
  const recipient = normalizedEmail.value
  try {
    const result = await merchantApi.register(recipient, code.value, password.value)
    const newUsername = registrationUsername(result)
    if (!newUsername) {
      throw new MerchantApiError('平台未能返回用户名。若已收到注册成功邮件，请使用邮件中的用户名登录。', 200, 'INVALID_RESPONSE')
    }
    if (result.token && result.user) session.establishMerchant(result.token, result.user)
    showRegistered(newUsername, recipient)
  } catch (failure) {
    if (!(failure instanceof MerchantApiError) || failure.code !== 'E2012') throw failure
    const newUsername = registrationUsername(failure.data)
    if (newUsername) showRegistered(newUsername, recipient)
    else await router.replace({ name: 'login', query: { ...query.value, registered: '1' } })
  }
}

async function submit() {
  if (busy.value || sending.value) return
  error.value = ''
  if (needsEmail.value && !validEmail(normalizedEmail.value)) {
    error.value = '请输入有效的邮箱地址。'
    return
  }
  if (needsEmail.value && !validEmailCode(code.value)) {
    error.value = '请输入邮件中的 6 位数字验证码。'
    return
  }
  if (needsPassword.value && (!password.value.trim() || password.value.includes('\0'))) {
    error.value = '请输入有效的密码。'
    return
  }
  if (registering.value) {
    const passwordBytes = new TextEncoder().encode(password.value).length
    if (passwordBytes < 8 || passwordBytes > 72) {
      error.value = '密码长度须为 8 至 72 个 UTF-8 字节。'
      return
    }
  } else if (method.value === 'password' && !username.value.trim()) {
    error.value = '请输入用户名。'
    return
  }

  busy.value = true
  try {
    if (registering.value) await register()
    else {
      const input = method.value === 'password'
        ? { username: username.value.trim(), password: password.value }
        : { email: normalizedEmail.value, code: code.value }
      await session.login(input)
      password.value = ''
      code.value = ''
      await router.replace({ name: 'home', query: query.value })
    }
  } catch (failure) {
    const fallback = registering.value ? '注册失败，请稍后重试。' : '登录失败，请稍后重试。'
    error.value = failure instanceof OpsApiError || failure instanceof MerchantApiError ? failure.message : fallback
  } finally {
    busy.value = false
  }
}

watch([registering, method], () => {
  password.value = ''
  code.value = ''
  revealed.value = false
  error.value = ''
})
watch(() => route.query.registered, (value) => {
  if (value === '1') method.value = 'email'
})
watch(registering, (value) => {
  if (!value) registered.value = null
})
</script>

<template>
  <main class="login-frame">
    <div class="login-illustration-panel">
      <LoginGroupIllustration />
    </div>

    <section class="login-sheet" aria-labelledby="login-title">
      <div class="login-form">
        <div class="login-wordmark">
          <BrandMark />
          <strong>团一团开放平台</strong>
        </div>
        <div class="login-form-heading">
          <h1 id="login-title" ref="heading" tabindex="-1">{{ title }}</h1>
          <p v-if="registering && !registered">注册后即可提交和查看商城入驻申请。</p>
        </div>

        <RegistrationSuccess
          v-if="registered" :username="registered.username" :email="registered.email"
          :signed-in="Boolean(session.merchant)" :redirect="redirect"
        />
        <template v-else>
          <TabsRoot v-model="method" class="login-fields">
            <TabsList v-if="!registering" class="login-methods" aria-label="登录方式">
              <TabsTrigger class="login-method" value="password" :disabled="busy || sending">账号密码</TabsTrigger>
              <TabsTrigger class="login-method" value="email" :disabled="busy || sending">邮箱验证码</TabsTrigger>
            </TabsList>
            <component :is="registering ? 'div' : TabsContent" v-bind="registering ? {} : { value: method }" class="login-fields">
              <p v-if="error" class="form-error" role="alert">{{ error }}</p>
              <p v-else-if="!registering && route.query.registered === '1'" class="session-notice" role="status">
                账号已注册，请使用邮箱验证码或邮件中的用户名登录。
              </p>
              <p v-else-if="!registering && session.expired" class="session-notice" role="status">会话已失效，请重新登录。</p>
              <p v-else-if="!registering && route.query.logout === 'unconfirmed'" class="session-notice" role="status">
                本地会话已退出，暂未收到服务端确认。
              </p>

              <form class="login-fields" @submit.prevent="submit">
                <div v-if="!needsEmail" class="login-field">
                  <label for="login-username" class="field-label">用户名</label>
                  <input
                    id="login-username" v-model="username" class="field-input" type="text"
                    name="username" autocomplete="username" autocapitalize="none" spellcheck="false"
                    maxlength="64" required :disabled="busy"
                  />
                </div>
                <div v-else class="login-field">
                  <label for="login-email" class="field-label">邮箱</label>
                  <input
                    id="login-email" v-model.trim="email" class="field-input" type="email" name="email"
                    maxlength="254" autocomplete="email" autocapitalize="none" spellcheck="false"
                    placeholder="name@example.com" required :disabled="busy || sending"
                  />
                </div>
                <EmailCodeField
                  v-show="needsEmail" v-model="code" v-model:sending="sending" :email="normalizedEmail"
                  :purpose="registering ? 'register' : 'login'" :send="registering ? merchantApi.sendCode : platformApi.sendLoginCode"
                  :disabled="!needsEmail || busy"
                />
                <div v-if="needsPassword" class="login-field">
                  <label for="login-password" class="field-label">{{ registering ? '设置密码' : '密码' }}</label>
                  <div class="password-field">
                    <input
                      id="login-password" v-model="password" class="field-input" :type="revealed ? 'text' : 'password'"
                      name="password" :autocomplete="registering ? 'new-password' : 'current-password'"
                      :aria-describedby="registering ? 'registration-password-hint' : undefined"
                      maxlength="72" required :disabled="busy"
                    />
                    <button
                      class="icon-button password-toggle" type="button" :aria-pressed="revealed"
                      :aria-label="revealed ? '隐藏密码' : '显示密码'" @click="revealed = !revealed"
                    >
                      <EyeOff v-if="revealed" :size="17" aria-hidden="true" />
                      <Eye v-else :size="17" aria-hidden="true" />
                    </button>
                  </div>
                  <p v-if="registering" id="registration-password-hint" class="login-hint">密码长度为 8 至 72 个 UTF-8 字节。</p>
                </div>

                <Button class="login-submit" type="submit" :disabled="busy || sending">
                  {{ busy ? (registering ? '注册中…' : '登录中…') : (registering ? '注册' : '登录') }}
                  <LoaderCircle v-if="busy" class="spinner" :size="17" aria-hidden="true" />
                  <ArrowRight v-else :size="17" aria-hidden="true" />
                </Button>
              </form>
            </component>
          </TabsRoot>

          <p class="login-switch">
            {{ registering ? '已有账号？' : '首次申请商城入驻？' }}
            <RouterLink v-if="!busy && !sending" :to="{ name: registering ? 'login' : 'register', query }">
              {{ registering ? '去登录' : '商城开发者注册' }}
            </RouterLink>
          </p>
        </template>
      </div>
    </section>
  </main>
</template>
