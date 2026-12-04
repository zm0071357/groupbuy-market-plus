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
import MallConfigView from './views/MallConfigView.vue'
import DccConfigView from './views/DccConfigView.vue'
import { ALL_NAVIGATION } from './system-navigation'

const workbenchViews = {
  users: UsersView, roles: RolesView, permissions: PermissionsView, menus: MenusView,
  'mall-config': MallConfigView, 'dcc-config': DccConfigView,
}

export function createOpsRouter(pinia: Pinia) {
  const session = useSessionStore(pinia)
  const router = createRouter({
    history: createWebHistory(),
    routes: [
      { path: '/login', name: 'login', component: LoginView, meta: { title: '登录' } },
      { path: '/session-unavailable', name: 'session-error', component: SessionErrorView, meta: { title: '连接失败' } },
      {
        path: '/',
        component: ConsoleLayout,
        meta: { authenticated: true },
        children: [
          { path: '', name: 'home', component: AccountView },
          { path: 'account', name: 'account', component: AccountView, meta: { title: '我的账号' } },
          ...ALL_NAVIGATION.map(({ name, path, label, permission, section }) => ({
            name,
            path,
            component: workbenchViews[name],
            meta: { title: label, section, permission },
          })),
        ],
      },
      { path: '/:pathMatch(.*)*', redirect: { name: 'home' } },
    ],
  })

  router.beforeEach(async (to) => {
    if (to.name === 'session-error') return session.token ? true : { name: 'login' }

    if (session.token && !session.user) {
      try {
        await session.restore()
      } catch {
        return session.token ? { name: 'session-error' } : { name: 'login' }
      }
    }

    if (!session.user) return to.meta.authenticated ? { name: 'login' } : true

    if (to.name === 'home' || to.name === 'login') {
      return { name: ALL_NAVIGATION.find(item => session.hasPermission(item.permission))?.name ?? 'account' }
    }

    if (typeof to.meta.permission === 'string' && !session.hasPermission(to.meta.permission)) {
      return { name: 'account' }
    }

    return true
  })

  router.afterEach((to) => {
    document.title = to.meta.title ? `${to.meta.title} · 拼团中台` : '拼团中台'
  })

  return router
}
