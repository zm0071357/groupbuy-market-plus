<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { ChevronRight, ClipboardList, LogOut, Megaphone, Menu, Store, UserRound, X } from 'lucide-vue-next'
import { DialogClose, DialogContent, DialogOverlay, DialogPortal, DialogRoot, DialogTitle, DialogTrigger } from 'reka-ui'
import { useSessionStore } from '../stores/session'
import { NAVIGATION_GROUPS, canAccessNavigation } from '../system-navigation'
import BrandMark from './BrandMark.vue'

const session = useSessionStore()
const route = useRoute()
const router = useRouter()
const navigationOpen = ref(false)
const signingOut = ref(false)
const displayName = computed(() => session.operator?.displayName || session.merchant?.email || session.user?.username || '用户')
const initial = computed(() => Array.from(displayName.value)[0] || '员')
const merchantNavigation = [
  { label: '商城接入', items: [{ name: 'merchant-applications', label: '我的申请', icon: ClipboardList }] },
  { label: '商城运营', items: [{ name: 'mall-campaigns', label: '商城大促', icon: Megaphone }] },
  { label: '商铺经营', items: [{ name: 'merchant-shops', label: '我的商铺', icon: Store }] },
]
const visibleGroups = computed(() => session.merchant
  ? merchantNavigation.filter(group => {
    if (group.label === '商城接入') return session.canApply
    if (group.label === '商城运营') return session.campaignAccess.length > 0
    return true
  })
  : NAVIGATION_GROUPS.map(group => ({
    label: group.label,
    items: group.items.filter(link => canAccessNavigation(link, session.hasPermission)),
  })).filter(group => group.items.length > 0))

watch(() => session.merchant?.id, (accountId) => {
  if (accountId) void session.refreshCampaignAccess().catch(() => {})
}, { immediate: true })

function sectionSelected(name: string) {
  return (name === 'merchant-applications' && route.meta.merchantOnboarding)
    || (name === 'merchant-shops' && route.meta.merchantShops)
    || (name === 'shop-applications' && route.meta.shopApplication)
}

async function logout() {
  signingOut.value = true
  const confirmed = session.logout().then(() => true, () => false)
  await router.replace({ name: 'login' })
  if (!await confirmed && router.currentRoute.value.name === 'login' && !session.token) {
    await router.replace({ name: 'login', query: { logout: 'unconfirmed' } })
  }
  signingOut.value = false
}
</script>

<template>
  <div class="console-frame">
    <a class="skip-link" href="#content">跳到主内容</a>
    <aside class="console-sidebar" aria-label="桌面导航">
      <RouterLink :to="{ name: 'home' }" class="console-brand" aria-label="团一团开放平台首页">
        <BrandMark />
        <span>团一团<small>开放平台</small></span>
      </RouterLink>

      <nav class="navigation-stack" aria-label="主菜单">
        <section v-for="group in visibleGroups" :key="group.label" class="navigation-group" :aria-label="group.label">
          <div class="navigation-label">{{ group.label }}</div>
          <RouterLink
            v-for="link in group.items" :key="link.name" :to="{ name: link.name }" class="navigation-link"
            :class="{ 'navigation-current': sectionSelected(link.name) }"
          >
            <component :is="link.icon" :size="17" aria-hidden="true" /> {{ link.label }}
          </RouterLink>
        </section>
        <RouterLink :to="{ name: 'account' }" class="navigation-link account-link">
          <UserRound :size="17" aria-hidden="true" /> 我的账号
        </RouterLink>
      </nav>

      <div class="sidebar-account">
        <span class="account-initial" aria-hidden="true">{{ initial }}</span>
        <div class="sidebar-identity">
          <strong :title="displayName">{{ displayName }}</strong>
          <small :title="session.user?.username">{{ session.user?.username }}</small>
        </div>
        <button class="icon-button" type="button" title="退出登录" aria-label="退出登录" :disabled="signingOut" @click="logout">
          <LogOut :size="16" aria-hidden="true" />
        </button>
      </div>
    </aside>

    <header class="console-topbar">
      <DialogRoot v-model:open="navigationOpen">
        <DialogTrigger as-child>
          <button class="icon-button mobile-menu" type="button" aria-label="打开菜单">
            <Menu :size="20" aria-hidden="true" />
          </button>
        </DialogTrigger>
        <DialogPortal>
          <DialogOverlay class="mobile-nav-overlay" />
          <DialogContent class="mobile-nav-panel" :aria-describedby="undefined">
            <div class="mobile-nav-heading">
              <BrandMark />
              <DialogTitle>团一团开放平台</DialogTitle>
              <DialogClose as-child>
                <button type="button" class="icon-button" aria-label="关闭菜单"><X :size="20" /></button>
              </DialogClose>
            </div>
            <nav class="navigation-stack" aria-label="移动端主菜单">
              <section v-for="group in visibleGroups" :key="group.label" class="navigation-group" :aria-label="group.label">
                <div class="navigation-label">{{ group.label }}</div>
                <RouterLink
                  v-for="link in group.items" :key="link.name" :to="{ name: link.name }"
                  class="navigation-link" @click="navigationOpen = false"
                  :class="{ 'navigation-current': sectionSelected(link.name) }"
                >
                  <component :is="link.icon" :size="17" aria-hidden="true" /> {{ link.label }}
                </RouterLink>
              </section>
              <RouterLink :to="{ name: 'account' }" class="navigation-link" @click="navigationOpen = false">
                <UserRound :size="17" aria-hidden="true" /> 我的账号
              </RouterLink>
            </nav>
            <button class="button button-secondary mobile-logout" type="button" :disabled="signingOut" @click="logout">
              <LogOut :size="16" aria-hidden="true" /> 退出登录
            </button>
          </DialogContent>
        </DialogPortal>
      </DialogRoot>
      <nav class="breadcrumb" aria-label="当前位置">
        <template v-if="route.meta.section">
          <span>{{ route.meta.section }}</span><ChevronRight :size="14" aria-hidden="true" />
        </template>
        <span aria-current="page">{{ route.meta.title }}</span>
      </nav>
    </header>

    <main id="content" class="console-sheet" tabindex="-1">
      <RouterView />
    </main>
  </div>
</template>
