<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, Eye, EyeOff, LoaderCircle } from 'lucide-vue-next'
import BrandMark from '../components/BrandMark.vue'
import Button from '../components/ui/Button.vue'
import { useSessionStore } from '../stores/session'
import { OpsApiError } from '../api/ops'

const router = useRouter()
const route = useRoute()
const session = useSessionStore()
const username = ref('')
const password = ref('')
const revealed = ref(false)
const busy = ref(false)
const error = ref('')

async function submit() {
  if (busy.value) return
  error.value = ''
  if (!username.value.trim() || !password.value) {
    error.value = '请输入登录名和密码。'
    return
  }

  busy.value = true
  try {
    await session.login(username.value.trim(), password.value)
    password.value = ''
    await router.replace({ name: 'home' })
  } catch (failure) {
    error.value = failure instanceof OpsApiError ? failure.message : '登录失败，请稍后重试。'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <main class="login-frame">
    <section class="login-brand-panel" aria-labelledby="brand-title">
      <div class="login-wordmark"><BrandMark /><span>拼团中台</span></div>
      <div class="login-identity">
        <div class="formation" aria-hidden="true">
          <i class="formation-link link-first"></i>
          <i class="formation-link link-second"></i>
          <i class="formation-node node-first"></i>
          <i class="formation-node node-second"></i>
          <i class="formation-node node-third"></i>
        </div>
        <h2 id="brand-title">运营工作台</h2>
      </div>
    </section>

    <section class="login-sheet" aria-labelledby="login-title">
      <form class="login-form" @submit.prevent="submit">
        <div class="login-form-heading">
          <h1 id="login-title">登录</h1>
          <p>使用你的内部运营账号。</p>
        </div>

        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-else-if="session.expired" class="session-notice" role="status">会话已失效，请重新登录。</p>
        <p v-else-if="route.query.logout === 'unconfirmed'" class="session-notice" role="status">
          本地会话已退出，暂未收到运营服务的确认。
        </p>

        <div class="login-field">
          <label for="login-username" class="field-label">登录名</label>
          <input
            id="login-username" v-model="username" class="field-input" type="text"
            name="username" autocomplete="username" autocapitalize="none" spellcheck="false"
            maxlength="64" placeholder="请输入登录名" required :disabled="busy"
          />
        </div>
        <div class="login-field">
          <label for="login-password" class="field-label">密码</label>
          <div class="password-field">
            <input
              id="login-password" v-model="password" class="field-input" :type="revealed ? 'text' : 'password'"
              name="password" autocomplete="current-password" maxlength="72" placeholder="请输入密码"
              required :disabled="busy"
            />
            <button
              class="icon-button password-toggle" type="button" :aria-pressed="revealed"
              :aria-label="revealed ? '隐藏密码' : '显示密码'" @click="revealed = !revealed"
            >
              <EyeOff v-if="revealed" :size="17" aria-hidden="true" />
              <Eye v-else :size="17" aria-hidden="true" />
            </button>
          </div>
        </div>

        <Button class="login-submit" type="submit" :disabled="busy">
          {{ busy ? '登录中…' : '登录' }}
          <LoaderCircle v-if="busy" class="spinner" :size="17" aria-hidden="true" />
          <ArrowRight v-else :size="17" aria-hidden="true" />
        </Button>
      </form>
    </section>
  </main>
</template>
