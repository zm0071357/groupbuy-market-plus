import type { Pinia } from 'pinia'
import { createRouter, createWebHistory } from 'vue-router'
import { useSessionStore } from './stores/session'
import ConsoleLayout from './components/ConsoleLayout.vue'
import LoginView from './views/LoginView.vue'
import PortalLayout from './views/portal/PortalLayout.vue'
import AccountView from './views/AccountView.vue'
import SessionErrorView from './views/SessionErrorView.vue'
import UsersView from './views/UsersView.vue'
import RolesView from './views/RolesView.vue'
import PermissionsView from './views/PermissionsView.vue'
import MenusView from './views/MenusView.vue'
import ApplicationsView from './views/ApplicationsView.vue'
import DashboardView from './views/DashboardView.vue'
import MallConfigView from './views/MallConfigView.vue'
import ShopApplicationsView from './views/shop-onboarding/ShopApplicationsView.vue'
import ShopApplicationView from './views/shop-onboarding/ShopApplicationView.vue'
import MallCampaignsView from './views/merchant/MallCampaignsView.vue'
import ShopCampaignsView from './views/merchant/ShopCampaignsView.vue'
import MerchantShopsView from './views/merchant/ShopsView.vue'
import MerchantShopView from './views/merchant/ShopView.vue'
import MerchantApplicationCreateView from './views/merchant/ApplicationCreateView.vue'
import MerchantApplicationView from './views/merchant/ApplicationView.vue'
import MerchantApplicationsView from './views/merchant/ApplicationsView.vue'
import DeveloperMallsView from './views/developer/DeveloperMallsView.vue'
import DeveloperMallView from './views/developer/DeveloperMallView.vue'
import DeveloperCollaborationView from './views/developer/DeveloperCollaborationView.vue'
import DeveloperMallRecoveryView from './views/DeveloperMallRecoveryView.vue'
import { CONFIG_PERMISSIONS, WORKFLOW_PERMISSIONS } from './api/ops'
import { ALL_NAVIGATION, canAccessNavigation } from './system-navigation'
import { isInternalPlatform, platformName } from './platform'

const workbenchViews = {
  users: UsersView, roles: RolesView, permissions: PermissionsView, menus: MenusView,
  workbench: DashboardView, applications: ApplicationsView, 'mall-recovery': DeveloperMallRecoveryView, 'shop-applications': ShopApplicationsView, malls: MallConfigView,
  'activity-enforcement': () => import('./views/ActivityEnforcementView.vue'),
  'dcc-config': () => import('./views/DccConfigView.vue'),
}

export function createOpsRouter(pinia: Pinia) {
  const session = useSessionStore(pinia)
  const router = createRouter({
    history: createWebHistory(isInternalPlatform ? '/internal/' : '/'),
    scrollBehavior(to, from, savedPosition) {
      if (savedPosition) return savedPosition
      if (to.meta.portalAuth || from.meta.portalAuth) return
      if (to.name === 'portal-docs' && to.hash) return { el: to.hash }
      if (to.meta.portal && to.path !== from.path) return { top: 0 }
    },
    routes: isInternalPlatform ? [
      { path: '/login', name: 'login', component: () => import('./views/InternalLoginView.vue'), meta: { title: '登录' } },
      { path: '/session-unavailable', name: 'session-error', component: SessionErrorView, meta: { title: '连接失败' } },
      {
        path: '/',
        component: ConsoleLayout,
        meta: { authenticated: true },
        children: [
          { path: '', name: 'home', component: AccountView },
          { path: 'account', name: 'account', component: AccountView, meta: { title: '我的账号' } },
          {
            path: 'onboarding/malls/:mallId/notification',
            name: 'mall-notification',
            component: () => import('./views/MallNotificationView.vue'),
            meta: { title: '接入配置', section: '商城管理', permission: CONFIG_PERMISSIONS.mallUpdate, mallManagement: true },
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
    ] : [
      {
        path: '/',
        component: PortalLayout,
        meta: { portal: true },
        children: [
          { path: '', name: 'portal-home', component: () => import('./views/portal/PortalHome.vue') },
          { path: 'product', name: 'portal-product', component: () => import('./views/portal/PortalProduct.vue'), meta: { title: '产品介绍' } },
          { path: 'docs', name: 'portal-docs', component: () => import('./views/portal/PortalDocs.vue'), meta: { title: 'API 文档' } },
          { path: 'faq', name: 'portal-faq', component: () => import('./views/portal/PortalFaq.vue'), meta: { title: '常见问题' } },
          { path: 'login', name: 'login', component: LoginView, meta: { title: '登录', portalAuth: true } },
          { path: 'register', name: 'register', component: LoginView, meta: { title: '商城开发者注册', portalAuth: true } },
        ],
      },
      {
        path: '/workspace/shop', name: 'shop-workspace',
        component: () => import('./views/workspace/ShopWorkspaceView.vue'),
        meta: { title: '拼团管理', shopWorkspace: true },
      },
      {
        path: '/workspace/mall', name: 'mall-workspace',
        component: () => import('./views/workspace/MallWorkspaceView.vue'),
        meta: { title: '商城运营工作台', mallWorkspace: true },
      },
      { path: '/session-unavailable', name: 'session-error', component: SessionErrorView, meta: { title: '连接失败' } },
      {
        path: '/',
        component: ConsoleLayout,
        meta: { authenticated: true },
        children: [
          { path: 'console', name: 'home', component: AccountView },
          { path: 'account', name: 'account', component: AccountView, meta: { title: '我的账号' } },
          {
            path: 'onboarding', name: 'merchant-applications', component: MerchantApplicationsView,
            meta: { title: '我的申请', section: '开发者中心', merchantOnboarding: true },
          },
          {
            path: 'onboarding/new', name: 'merchant-application-create', component: MerchantApplicationCreateView,
            meta: { title: '提交入驻申请', section: '开发者中心', merchantOnboarding: true },
          },
          {
            path: 'onboarding/:id(\\d+)', name: 'merchant-application', component: MerchantApplicationView,
            meta: { title: '申请详情', section: '开发者中心', merchantOnboarding: true },
          },
          {
            path: 'developer/malls', name: 'developer-malls', component: DeveloperMallsView,
            meta: { title: '我的商城', section: '开发者中心', merchantOnboarding: true, developerMall: true },
          },
          {
            path: 'developer/malls/:mallId', name: 'developer-mall', component: DeveloperMallView,
            meta: { title: '商城接入', section: '开发者中心', merchantOnboarding: true, developerMall: true },
          },
          {
            path: 'developer/collaboration', name: 'developer-collaboration', component: DeveloperCollaborationView,
            meta: { title: '邀请与交接', section: '开发者中心', merchantOnboarding: true },
          },
          {
            path: 'onboarding/shop-applications/:id(\\d+)', name: 'shop-application', component: ShopApplicationView,
            meta: {
              title: '商铺申请详情', section: '商城接入', shopApplication: true,
              permission: WORKFLOW_PERMISSIONS.shopApplications,
            },
          },
          {
            path: 'shops', name: 'merchant-shops', component: MerchantShopsView,
            meta: { title: '我的商铺', section: '商铺经营', merchantShops: true },
          },
          {
            path: 'shops/:id(\\d+)', name: 'merchant-shop', component: MerchantShopView,
            meta: { title: '商铺工作区', section: '商铺经营', merchantShops: true },
          },
          {
            path: 'mall-campaigns', name: 'mall-campaigns', component: MallCampaignsView,
            meta: { title: '商城大促', section: '商城运营', merchantCampaigns: true },
          },
          {
            path: 'shops/:id(\\d+)/campaigns', name: 'shop-campaigns', component: ShopCampaignsView,
            meta: { title: '大促报名', section: '商铺经营', merchantShops: true },
          },
          ...ALL_NAVIGATION.map(item => ({
            name: item.name,
            path: item.path,
            component: workbenchViews[item.name],
            meta: { title: item.label, section: item.section, shopApplication: item.name === 'shop-applications' },
          })),
        ],
      },
      { path: '/:pathMatch(.*)*', redirect: { name: 'portal-home' } },
    ],
  })

  function requestedDestination(value: unknown) {
    if (typeof value !== 'string' || !/^\/(?![\/\\])/.test(value)) return undefined
    const destination = router.resolve(value)
    return destination.name !== 'home' && destination.meta.authenticated ? destination.fullPath : undefined
  }

  router.beforeEach(async (to) => {
    if (to.meta.shopWorkspace || to.meta.mallWorkspace
      || (to.meta.portal && to.name !== 'login' && to.name !== 'register')) return true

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
      if (session.canApply) return { name: 'developer-malls' }
      if (session.merchant?.landingPath === '/shops') return { name: 'merchant-shops' }
      return { name: ALL_NAVIGATION.find(item => canAccessNavigation(item, session.hasPermission))?.name ?? 'account' }
    }

    if (to.meta.merchantOnboarding && !session.canApply) return { name: 'account' }
    if ((to.meta.merchantShops || to.meta.merchantCampaigns) && !session.merchant) return { name: 'account' }
    if (typeof to.meta.permission === 'string' && !session.hasPermission(to.meta.permission)) {
      return { name: 'account' }
    }

    const target = ALL_NAVIGATION.find(item => item.name === to.name)
    if (target && !canAccessNavigation(target, session.hasPermission)) {
      return { name: 'account' }
    }

    return true
  })

  router.afterEach(to => {
    document.title = to.meta.title ? `${to.meta.title} · 团一团${platformName}` : `团一团${platformName}`
  })

  return router
}
