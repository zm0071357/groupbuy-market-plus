<script setup lang="ts">
import { computed, onUnmounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ArrowRight, Eye, EyeOff } from 'lucide-vue-next'
import BrandMark from '../components/BrandMark.vue'
import { errorMessage, MerchantApiError, merchantApi } from '../api'
import { establishSession, sessionExpired } from '../session'

const route = useRoute()
const router = useRouter()
const registering = computed(() => route.name === 'register')
const email = ref('')
const password = ref('')
const verificationCode = ref('')
const reveal = ref(false)
const submitting = ref(false)
const sending = ref(false)
const error = ref('')
const codeNotice = ref('')
const now = ref(Date.now())
const cooldowns = reactive(new Map<string, number>())
let timer: ReturnType<typeof setInterval> | undefined
const normalizedEmail = computed(() => email.value.trim().toLowerCase())
const wait = computed(() =>
  Math.max(0, Math.ceil(((cooldowns.get(normalizedEmail.value) ?? 0) - now.value) / 1000)),
)

function validEmail(value: string) {
  return value.length <= 254 && /^[\x21-\x7e]+$/.test(value) && /^[^@]+@[^@.]+(?:\.[^@.]+)+$/.test(value)
}

async function sendCode() {
  if (sending.value || wait.value || submitting.value) return
  error.value = ''
  codeNotice.value = ''
  const recipient = normalizedEmail.value
  if (!validEmail(recipient)) {
    error.value = '请输入有效的邮箱地址。'
    return
  }
  sending.value = true
  try {
    const result = await merchantApi.sendCode(recipient)
    now.value = Date.now()
    if (Number.isFinite(result.retryAfterSeconds) && result.retryAfterSeconds > 0) {
      cooldowns.set(recipient, now.value + result.retryAfterSeconds * 1000)
      timer ??= setInterval(() => { now.value = Date.now() }, 500)
    }
    if (recipient === normalizedEmail.value) codeNotice.value = '验证码请求已受理，请查看邮箱。'
  } catch (failure) {
    error.value = errorMessage(failure, '验证码请求失败，请稍后重试。')
  } finally {
    sending.value = false
  }
}

async function submit() {
  if (submitting.value || sending.value) return
  error.value = ''
  const isRegistration = registering.value
  if (!validEmail(normalizedEmail.value)) {
    error.value = '请输入有效的邮箱地址。'
    return
  }
  const passwordBytes = new TextEncoder().encode(password.value).length
  if (isRegistration && (!/^\d{6}$/.test(verificationCode.value) || passwordBytes < 8 || passwordBytes > 72)) {
    error.value = !/^\d{6}$/.test(verificationCode.value)
      ? '请输入邮件中的 6 位数字验证码。'
      : '密码的长度需为 8 至 72 字节。'
    return
  }
  submitting.value = true
  try {
    const result = isRegistration
      ? await merchantApi.register(normalizedEmail.value, verificationCode.value, password.value)
      : await merchantApi.login(normalizedEmail.value, password.value)
    establishSession(result)
    password.value = ''
    verificationCode.value = ''
    await router.replace({ name: 'applications' })
  } catch (failure) {
    if (failure instanceof MerchantApiError && failure.code === 'E2012') {
      await router.replace({ name: 'login', query: { registered: '1' } })
    } else {
      error.value = errorMessage(failure, isRegistration ? '注册失败，请稍后重试。' : '登录失败，请稍后重试。')
    }
  } finally {
    submitting.value = false
  }
}

watch(registering, () => {
  password.value = ''
  verificationCode.value = ''
  reveal.value = false
  error.value = ''
  codeNotice.value = ''
})
watch(normalizedEmail, () => { codeNotice.value = '' })
onUnmounted(() => clearInterval(timer))
</script>

<template>
  <main class="auth-frame">
    <section class="auth-guide" aria-labelledby="auth-guide-title">
      <BrandMark />
      <div>
        <h2 id="auth-guide-title">商城接入</h2>
        <ol class="connection-steps">
          <li><strong>提交资料</strong><span>填写商城信息和 HTTPS 回调地址</span></li>
          <li><strong>运营审核</strong><span>通过后由平台分配商城编号</span></li>
          <li><strong>联调开通</strong><span>在商家平台查看开通进度</span></li>
        </ol>
      </div>
    </section>

    <section class="auth-sheet" aria-labelledby="auth-title">
      <div class="mobile-brand"><BrandMark /></div>
      <header class="auth-heading">
        <h1 id="auth-title" tabindex="-1">{{ registering ? '商城开发者注册' : '登录商家平台' }}</h1>
        <p>{{ registering ? '注册后可提交和查看入驻申请。' : '商家请使用所属商城发放的账号。' }}</p>
      </header>

      <p v-if="error" class="notice notice-error" role="alert">{{ error }}</p>
      <p v-else-if="route.query.registered === '1' && !registering" class="notice" role="status">账号已注册，请使用邮箱和密码登录。</p>
      <p v-else-if="sessionExpired && !registering" class="notice" role="status">会话已失效，请重新登录。</p>
      <p v-else-if="route.query.logout === 'unconfirmed' && !registering" class="notice" role="status">本地会话已退出，暂未收到服务端确认。</p>

      <form class="auth-form" @submit.prevent="submit">
        <fieldset class="fields" :disabled="submitting">
          <div class="field">
            <label for="auth-email">邮箱</label>
            <input
              id="auth-email" v-model.trim="email" type="email" name="email" maxlength="254"
              autocomplete="username" autocapitalize="none" spellcheck="false" placeholder="name@example.com"
              required
            />
          </div>
          <div v-if="registering" class="field">
            <label for="auth-code">邮箱验证码</label>
            <div class="code-row">
              <input
                id="auth-code" v-model.trim="verificationCode" name="verificationCode" inputmode="numeric"
                maxlength="6" pattern="[0-9]{6}" autocomplete="one-time-code" placeholder="6 位数字" required
              />
              <button type="button" class="button button-secondary" :disabled="sending || wait > 0" @click="sendCode">
                {{ sending ? '发送中…' : wait > 0 ? `${wait} 秒后重发` : '发送验证码' }}
              </button>
            </div>
            <p v-if="codeNotice" class="field-hint" role="status">{{ codeNotice }}</p>
          </div>
          <div class="field">
            <label for="auth-password">密码</label>
            <div class="password-input">
              <input
                id="auth-password" v-model="password" :type="reveal ? 'text' : 'password'" name="password"
                :autocomplete="registering ? 'new-password' : 'current-password'" maxlength="72"
                :placeholder="registering ? '设置登录密码' : '请输入密码'"
                :aria-describedby="registering ? 'password-hint' : undefined" required
              />
              <button
                type="button" class="icon-button" :aria-label="reveal ? '隐藏密码' : '显示密码'"
                :aria-pressed="reveal" @click="reveal = !reveal"
              >
                <EyeOff v-if="reveal" :size="18" aria-hidden="true" /><Eye v-else :size="18" aria-hidden="true" />
              </button>
            </div>
            <p v-if="registering" id="password-hint" class="field-hint">密码长度为 8 至 72 字节。</p>
          </div>
        </fieldset>

        <button type="submit" class="button button-primary auth-submit" :disabled="submitting || sending">
          {{ submitting ? (registering ? '注册中…' : '登录中…') : (registering ? '注册并登录' : '登录') }}
          <ArrowRight v-if="!submitting" :size="18" aria-hidden="true" />
        </button>
      </form>

      <p class="auth-switch">
        {{ registering ? '已有账号？' : '首次接入商城？' }}
        <RouterLink v-if="!submitting" :to="{ name: registering ? 'login' : 'register' }">
          {{ registering ? '去登录' : '商城开发者注册' }}
        </RouterLink>
      </p>
    </section>
  </main>
</template>
