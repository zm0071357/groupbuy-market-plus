<script setup lang="ts">
import { computed, nextTick, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { LogOut } from 'lucide-vue-next'
import BrandMark from './components/BrandMark.vue'
import { canApply } from './router'
import { currentUser, sessionExpired, signOut } from './session'

const route = useRoute()
const router = useRouter()
const onboarding = computed(canApply)

watch(sessionExpired, expired => {
  if (expired && route.meta.authenticated) void router.replace({ name: 'login' })
})
watch(() => route.path, () => {
  void nextTick(() => document.querySelector<HTMLElement>('main h1')?.focus())
})

async function logout() {
  // 清除本地会话并离开业务页面，等待服务端确认后更新提示。
  const confirmed = signOut().then(() => true, () => false)
  await router.replace({ name: 'login' })
  if (!await confirmed && router.currentRoute.value.name === 'login') {
    await router.replace({ name: 'login', query: { logout: 'unconfirmed' } })
  }
}
</script>

<template>
  <template v-if="route.meta.authenticated && currentUser">
    <a class="skip-link" href="#main-content">跳到主内容</a>
    <header class="portal-header">
      <div class="portal-header-inner">
        <RouterLink :to="{ name: onboarding ? 'applications' : 'account' }" class="brand-link" aria-label="团一团商家平台首页">
          <BrandMark />
        </RouterLink>
        <nav class="portal-navigation" aria-label="主菜单">
          <RouterLink
            v-if="onboarding" :to="{ name: 'applications' }"
            :class="{ active: route.meta.onboarding }"
          >商城入驻</RouterLink>
          <RouterLink :to="{ name: 'account' }" class="account-link" :title="currentUser.email">我的账号</RouterLink>
        </nav>
        <button type="button" class="button button-plain sign-out" aria-label="退出登录" @click="logout">
          <LogOut :size="16" aria-hidden="true" /> 退出<span class="sign-out-extra">登录</span>
        </button>
      </div>
    </header>
    <main id="main-content" class="portal-content" tabindex="-1">
      <RouterView />
    </main>
  </template>
  <RouterView v-else-if="!route.meta.authenticated" />
</template>
