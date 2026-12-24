<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { ChevronRight, ClipboardList, LogOut, Megaphone, Menu, Store, UsersRound, X } from 'lucide-vue-next'
import { DialogClose, DialogContent, DialogOverlay, DialogPortal, DialogRoot, DialogTitle, DialogTrigger } from 'reka-ui'
import { platformName } from '../platform'
import { useSessionStore } from '../stores/session'
import { NAVIGATION_GROUPS, canAccessNavigation } from '../system-navigation'
import BrandMark from './BrandMark.vue'
import ConsoleNavigation from './ConsoleNavigation.vue'

const session = useSessionStore()
const route = useRoute()
const router = useRouter()
const navigationOpen = ref(false)
const signingOut = ref(false)
const displayName = computed(() => session.operator?.displayName || session.merchant?.email || session.user?.username || '用户')
const initial = computed(() => Array.from(displayName.value)[0] || '员')
const merchantNavigation = [
  { label: '开发者中心', items: [
    { name: 'developer-malls', label: '我的商城', icon: Store },
    { name: 'merchant-applications', label: '我的申请', icon: ClipboardList },
    { name: 'developer-collaboration', label: '邀请与交接', icon: UsersRound },
  ] },
  { label: '商城运营', items: [{ name: 'mall-campaigns', label: '商城大促', icon: Megaphone }] },
  { label: '商铺经营', items: [{ name: 'merchant-shops', label: '我的商铺', icon: Store }] },
]
const visibleGroups = computed(() => session.merchant
  ? merchantNavigation.filter(group => {
    if (group.label === '开发者中心') return session.canApply
    if (group.label === '商城运营') return session.campaignAccess.length > 0
    return true
  })
  : NAVIGATION_GROUPS.map(group => ({
    label: group.label,
    items: group.items.filter(link => canAccessNavigation(link, session.hasPermission)),
  })).filter(group => group.items.length > 0))

const navigationGroups = computed(() => visibleGroups.value.map(group => ({
  label: group.label,
  items: group.items.map(link => ({ ...link, current: Boolean(sectionSelected(link.name)) })),
})))

watch(() => session.merchant?.id, (accountId) => {
  if (accountId) void session.refreshCampaignAccess().catch(() => {})
}, { immediate: true })

function sectionSelected(name: string) {
  return (name === 'merchant-applications' && ['merchant-applications', 'merchant-application-create', 'merchant-application'].includes(String(route.name)))
    || (name === 'developer-malls' && route.meta.developerMall)
    || (name === 'merchant-shops' && route.meta.merchantShops)
    || (name === 'shop-applications' && route.meta.shopApplication)
    || (name === 'malls' && route.meta.mallManagement)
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
      <RouterLink :to="{ name: 'home' }" class="console-brand" :aria-label="`团一团${platformName}工作台`">
        <BrandMark />
        <span>团一团<small>{{ platformName }}</small></span>
      </RouterLink>

      <ConsoleNavigation label="主菜单" :groups="navigationGroups" />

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
              <DialogTitle>团一团{{ platformName }}</DialogTitle>
              <DialogClose as-child>
                <button type="button" class="icon-button" aria-label="关闭菜单"><X :size="20" /></button>
              </DialogClose>
            </div>
            <ConsoleNavigation label="移动端主菜单" :groups="navigationGroups" @select="navigationOpen = false" />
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
