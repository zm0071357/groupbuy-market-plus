<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import { ArrowUpRight, SunMoon, X } from 'lucide-vue-next'
import { DialogContent, DialogOverlay, DialogRoot } from 'reka-ui'
import { RouterLink, RouterView, useRouter, type RouteLocationNormalizedLoaded } from 'vue-router'
import BrandMark from '../../components/BrandMark.vue'
import LoginView from '../LoginView.vue'
import PortalHome from './PortalHome.vue'
import './portal.css'

type Theme = 'system' | 'light' | 'dark'

const storageKey = 'groupbuy.portal.theme'

function readTheme(): Theme {
  try {
    const value = localStorage.getItem(storageKey)
    if (value === 'light' || value === 'dark') return value
  } catch {
    // 限制浏览器存储时，仍可在本次访问切换。
  }
  return 'system'
}

const router = useRouter()
const background = shallowRef<RouteLocationNormalizedLoaded>()
const authOpen = computed(() => Boolean(router.currentRoute.value.meta.portalAuth))
const authBusy = ref(false)
let previousFocus: HTMLElement | null = null

watch(router.currentRoute, (route, before) => {
  if (!route.meta.portalAuth) {
    if (route.meta.portal) background.value = route
    authBusy.value = false
  } else if (before?.meta.portal && !before.meta.portalAuth) {
    previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
  }
}, { immediate: true })

function closeAuth() {
  if (authBusy.value) return
  const destination = background.value?.fullPath
  if (destination && router.options.history.state.back === destination) router.back()
  else void router.replace(destination ?? { name: 'portal-home' })
}

function restoreFocus(event: Event) {
  event.preventDefault()
  previousFocus?.focus({ preventScroll: true })
  previousFocus = null
}

const theme = ref<Theme>(readTheme())
watch(theme, value => {
  try {
    localStorage.setItem(storageKey, value)
  } catch {
    // 当前页面保留主题选择。
  }
})
</script>

<template>
  <div class="portal" :data-theme="theme">
    <a class="skip-link" href="#portal-content">跳到主内容</a>
    <header class="portal-header">
      <div class="portal-wrap portal-header-inner">
        <div class="portal-brand">
          <BrandMark />
          <span>团一团 <small>开放平台</small></span>
        </div>
        <nav class="portal-nav" aria-label="门户导航">
          <RouterLink :to="{ name: 'portal-home' }">首页</RouterLink>
          <RouterLink :to="{ name: 'portal-product' }">产品介绍</RouterLink>
          <RouterLink :to="{ name: 'portal-docs' }">API 文档</RouterLink>
          <RouterLink :to="{ name: 'portal-faq' }">常见问题</RouterLink>
        </nav>
        <div class="portal-header-actions">
          <label class="portal-theme">
            <SunMoon :size="17" aria-hidden="true" />
            <select v-model="theme" aria-label="切换主题">
              <option value="system">跟随系统</option>
              <option value="light">浅色</option>
              <option value="dark">深色</option>
            </select>
          </label>
          <RouterLink class="portal-login" aria-haspopup="dialog" :to="{ name: 'login' }">登录</RouterLink>
          <RouterLink class="portal-button portal-solid" aria-haspopup="dialog" :to="{ name: 'register' }">快速注册</RouterLink>
        </div>
      </div>
    </header>
    <div id="portal-content" tabindex="-1" class="portal-content">
      <RouterView v-if="background" :route="background" />
      <PortalHome v-else />
    </div>
    <footer class="portal-footer">
      <div class="portal-wrap portal-footer-inner">
        <span>团一团开放平台</span>
        <RouterLink :to="{ name: 'portal-docs' }">API 文档 <ArrowUpRight :size="15" aria-hidden="true" /></RouterLink>
      </div>
    </footer>
    <DialogRoot :open="authOpen" @update:open="open => !open && closeAuth()">
      <DialogOverlay class="portal-auth-overlay" />
      <DialogContent
        class="portal-auth-dialog" :aria-describedby="undefined" @interact-outside.prevent
        @close-auto-focus="restoreFocus"
      >
        <button type="button" class="icon-button portal-auth-close" aria-label="关闭弹窗" :disabled="authBusy" @click="closeAuth">
          <X :size="20" aria-hidden="true" />
        </button>
        <LoginView @busy-change="authBusy = $event" />
      </DialogContent>
    </DialogRoot>
  </div>
</template>
