<script setup lang="ts">
import { ref, watch } from 'vue'
import { ArrowUpRight, SunMoon } from 'lucide-vue-next'
import { RouterLink, RouterView } from 'vue-router'
import BrandMark from '../../components/BrandMark.vue'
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
          <RouterLink class="portal-login" :to="{ name: 'login' }">登录</RouterLink>
          <RouterLink class="portal-button portal-solid" :to="{ name: 'register' }">快速注册</RouterLink>
        </div>
      </div>
    </header>
    <div id="portal-content" tabindex="-1" class="portal-content">
      <RouterView />
    </div>
    <footer class="portal-footer">
      <div class="portal-wrap portal-footer-inner">
        <span>团一团开放平台</span>
        <RouterLink :to="{ name: 'portal-docs' }">API 文档 <ArrowUpRight :size="15" aria-hidden="true" /></RouterLink>
      </div>
    </footer>
  </div>
</template>
