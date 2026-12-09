import type { Pinia } from 'pinia'
import { createRouter, createWebHistory } from 'vue-router'
import { useSessionStore } from './stores/session'
import ConsoleLayout from './components/ConsoleLayout.vue'
import LoginView from './views/LoginView.vue'
import AccountView from './views/AccountView.vue'
import SessionErrorView from './views/SessionErrorView.vue'
import UsersView from './views/UsersView.vue'
import RolesView from './views/RolesView.vue'
import PermissionsView from './views/PermissionsView.vue'
import MenusView from './views/MenusView.vue'
import ApplicationsView from './views/ApplicationsView.vue'
import MerchantApplicationCreateView from './views/merchant/ApplicationCreateView.vue'
import MerchantApplicationView from './views/merchant/ApplicationView.vue'
import MerchantApplicationsView from './views/merchant/ApplicationsView.vue'
import { ALL_NAVIGATION, canAccessNavigation } from './system-navigation'

const workbenchViews = {
  users: UsersView, roles: RolesView, permissions: PermissionsView, menus: MenusView,
  applications: ApplicationsView,
}

export function createOpsRouter(pinia: Pinia) {
  const session = useSessionStore(pinia)
  const router = createRouter({
    history: createWebHistory(),
    routes: [
      { path: '/login', name: 'login', component: LoginView, meta: { title: '登录' } },
      { path: '/register', name: 'register', component: LoginView, meta: { title: '商城开发者注册' } },
      { path: '/session-unavailable', name: 'session-error', component: SessionErrorView, meta: { title: '连接失败' } },
      {
        path: '/',
        component: ConsoleLayout,
        meta: { authenticated: true },
        children: [
          { path: '', name: 'home', component: AccountView },
          { path: 'account', name: 'account', component: AccountView, meta: { title: '我的账号' } },
          {
            path: 'onboarding', name: 'merchant-applications', component: MerchantApplicationsView,
            meta: { title: '我的申请', section: '商城接入', merchantOnboarding: true },
          },
          {
            path: 'onboarding/new', name: 'merchant-application-create', component: MerchantApplicationCreateView,
            meta: { title: '提交入驻申请', section: '商城接入', merchantOnboarding: true },
          },
          {
            path: 'onboarding/:id(\\d+)', name: 'merchant-application', component: MerchantApplicationView,
            meta: { title: '申请详情', section: '商城接入', merchantOnboarding: true },
          },
          ...ALL_NAVIGATION.map(item => ({
            name: item.name,
            path: item.path,
            component: workbenchViews[item.name],
            meta: { title: item.label, section: item.section },
          })),
        ],
      },
      { path: '/:pathMatch(.*)*', redirect: { name: 'home' } },
    ],
  })

  function requestedDestination(value: unknown) {
    if (typeof value !== 'string' || !/^\/(?![\/\\])/.test(value)) return undefined
    const destination = router.resolve(value)
    return destination.name !== 'home' && destination.meta.authenticated ? destination.fullPath : undefined
  }

  router.beforeEach(async (to) => {
    const redirect = to.name === 'home' ? requestedDestination(to.query.redirect)
      : to.meta.authenticated ? to.fullPath : requestedDestination(to.query.redirect)
    const query = redirect ? { redirect } : {}

    if (to.name === 'session-error') return session.token ? true : { name: 'login' }

    if (session.token && !session.user) {
      try {
        await session.restore()
      } catch {
        return { name: session.token ? 'session-error' : 'login', query }
      }
    }

    if (!session.user) return to.meta.authenticated ? { name: 'login', query } : true

    if (to.name === 'home' || to.name === 'login' || to.name === 'register') {
      if (redirect) return redirect
      if (session.canApply) return { name: 'merchant-applications' }
      return { name: ALL_NAVIGATION.find(item => canAccessNavigation(item, session.hasPermission))?.name ?? 'account' }
    }

    if (to.meta.merchantOnboarding && !session.canApply) return { name: 'account' }

    const target = ALL_NAVIGATION.find(item => item.name === to.name)
    if (target && !canAccessNavigation(target, session.hasPermission)) {
      return { name: 'account' }
    }

    return true
  })

  router.afterEach(to => {
    document.title = to.meta.title ? `${to.meta.title} · 团一团开放平台` : '团一团开放平台'
  })

  return router
}
