import { createRouter, createWebHistory } from 'vue-router'
import { currentUser, restoreSession, sessionToken } from './session'
import AuthView from './views/AuthView.vue'
import ApplicationsView from './views/ApplicationsView.vue'
import ApplicationView from './views/ApplicationView.vue'
import ApplicationCreateView from './views/ApplicationCreateView.vue'
import AccountView from './views/AccountView.vue'
import SessionErrorView from './views/SessionErrorView.vue'

export function canApply() {
  return currentUser.value?.role === 'MALL_DEVELOPER' && currentUser.value.landingPath === '/onboarding'
}

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: { name: 'applications' } },
    { path: '/login', name: 'login', component: AuthView, meta: { title: '登录' } },
    { path: '/register', name: 'register', component: AuthView, meta: { title: '商城开发者注册' } },
    { path: '/session-unavailable', name: 'session-error', component: SessionErrorView, meta: { title: '会话连接失败' } },
    { path: '/account', name: 'account', component: AccountView, meta: { authenticated: true, title: '我的账号' } },
    {
      path: '/onboarding', name: 'applications', component: ApplicationsView,
      meta: { authenticated: true, onboarding: true, title: '商城入驻' },
    },
    {
      path: '/onboarding/new', name: 'application-create', component: ApplicationCreateView,
      meta: { authenticated: true, onboarding: true, title: '提交入驻申请' },
    },
    {
      path: '/onboarding/:id(\\d+)', name: 'application', component: ApplicationView,
      meta: { authenticated: true, onboarding: true, title: '申请详情' },
    },
    { path: '/:pathMatch(.*)*', redirect: { name: 'applications' } },
  ],
})

router.beforeEach(async to => {
  if (to.name === 'session-error') return sessionToken.value ? true : { name: 'login' }

  try {
    await restoreSession()
  } catch {
    return { name: 'session-error' }
  }

  if (!currentUser.value && to.meta.authenticated) return { name: 'login' }
  if (currentUser.value && (to.name === 'login' || to.name === 'register')) {
    return { name: canApply() ? 'applications' : 'account' }
  }
  if (to.meta.onboarding && !canApply()) return { name: 'account' }
  return true
})

router.afterEach(to => {
  document.title = to.meta.title ? `${to.meta.title} · 团一团商家平台` : '团一团商家平台'
})
