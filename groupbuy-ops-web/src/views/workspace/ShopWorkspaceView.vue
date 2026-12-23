<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ChevronLeft, ChevronRight, Plus, RefreshCw } from 'lucide-vue-next'
import BrandMark from '../../components/BrandMark.vue'
import Button from '../../components/ui/Button.vue'
import ShopDailyActivities from '../../components/shop-daily/ShopDailyActivities.vue'
import ShopHome from '../../components/workbenches/ShopHome.vue'
import ShopCampaignEnrollment from '../../components/campaign-enrollment/ShopCampaignEnrollment.vue'
import TeamStatisticsSummary from '../../components/workbenches/TeamStatisticsSummary.vue'
import { teamProgress } from '../../components/workbenches/operations-display'
import WorkbenchOrders from '../../components/workbenches/WorkbenchOrders.vue'
import {
  restoreWorkspaceSession, ShopWorkspaceError, shopWorkspaceApi, storeWorkspaceSession,
  type ShopActivity, type ShopActivityDetail, type ShopTeamDetail, type ShopWorkspaceSession, type WorkspacePage,
} from '../../api/shop-workspace'

const route = useRoute()
const router = useRouter()
const activityId = computed(() => typeof route.query.activity === 'string' ? route.query.activity : undefined)
const teamId = computed(() => activityId.value && typeof route.query.team === 'string' ? route.query.team : undefined)
const session = shallowRef<ShopWorkspaceSession | null>(null)
const workspaceView = computed(() => {
  const view = route.query.view
  return view === 'daily' || view === 'activity' || view === 'orders' || view === 'campaigns' ? view : 'home'
})
const dailyView = computed(() => workspaceView.value === 'daily' && !activityId.value)
const homeView = computed(() => workspaceView.value === 'home' && !activityId.value)
const ordersView = computed(() => workspaceView.value === 'orders' && !activityId.value)
const campaignsView = computed(() => workspaceView.value === 'campaigns' && !activityId.value)
const coreView = computed(() => Boolean(activityId.value) || workspaceView.value === 'activity')
const canManage = computed(() => session.value?.permission === 'MANAGE' && session.value.shopEligibility === 'ACTIVE')
const creatingDaily = computed(() => dailyView.value && route.query.mode === 'new')
const activities = shallowRef<WorkspacePage<ShopActivity>>()
const activity = shallowRef<ShopActivityDetail>()
const team = shallowRef<ShopTeamDetail>()
const page = computed(() => teamId.value ? team.value?.orders : activityId.value ? activity.value?.teams : activities.value)
const title = computed(() => teamId.value ? '组队详情' : activityId.value ? activity.value?.activityName ?? '活动详情' : dailyView.value ? '日常拼团' : ordersView.value ? '拼团订单' : campaignsView.value ? '商城大促' : homeView.value ? '商家运营工作台' : '本店拼团活动')

const titleElement = ref<HTMLElement>()
const busy = ref(true)
const error = ref('')
const entryError = ref('')
const canRetry = ref(false)
let launchCode: string | null = null
let request: AbortController | undefined
let retryPage = 1
let interactiveNavigation = false

const activityLabels: Record<string, string> = {
  DRAFT: '草稿', SCHEDULED: '待开始', ACTIVE: '活动中', ENDED: '已结束', OFFLINE: '已下架',
}
const teamLabels: Record<string, string> = {
  PROGRESS: '拼团中', COMPLETE: '已成团', FAIL: '未成团', COMPLETE_REFUND: '成团后有退单',
}
const orderLabels: Record<string, string> = {
  CREATE: '待支付', COMPLETE: '已支付', REFUND: '已退单', CLOSE: '已关闭',
}
const dateTime = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
})

function formatTime(value?: string | null) {
  const date = value ? Date.parse(value) : NaN
  return Number.isNaN(date) ? '—' : dateTime.format(date)
}

function clearData() {
  activities.value = undefined
  activity.value = undefined
  team.value = undefined
}

function restartRequest() {
  request?.abort()
  const current = new AbortController()
  request = current
  busy.value = true
  error.value = ''
  return current
}

function expireWorkspace(message: string) {
  session.value = null
  storeWorkspaceSession(null)
  launchCode = null
  clearData()
  entryError.value = message
  canRetry.value = false
}

function handleFailure(failure: unknown, exchange = false) {
  if (failure instanceof ShopWorkspaceError) {
    switch (failure.code) {
      case 'MALL_LOGIN_INVALID':
        expireWorkspace('商城登录已失效。')
        return
      case 'SHOP_ACCESS_DENIED':
        expireWorkspace('你没有这家店铺的访问权限。')
        return
      case 'SHOP_AUTHORIZATION_CHANGED':
        expireWorkspace('本店的授权已发生变化。')
        return
      case 'SHOP_ONBOARDING_SUSPENDED':
        expireWorkspace('这家店铺的拼团资格已暂停。')
        return
      case 'SHOP_LAUNCH_INVALID':
        expireWorkspace('本次跳转凭证已失效。')
        return
      case 'SHOP_SSO_INVALID_REQUEST':
        if (exchange) {
          expireWorkspace('本次跳转凭证无效。')
        } else {
          clearData()
          error.value = '无法打开这条记录，请返回后重新选择。'
          canRetry.value = false
        }
        return
      case 'SHOP_SESSION_INVALID':
        expireWorkspace('商铺会话已过期。')
        return
      case 'SHOP_RESOURCE_NOT_FOUND':
        error.value = '这条记录不存在或已不可访问。'
        canRetry.value = false
        clearData()
        return
      case 'SHOP_AUTHORIZATION_UNAVAILABLE':
        error.value = '暂时无法核验商城授权，请稍后重试。'
        canRetry.value = true
        return
    }
    if (failure.status === 401 || failure.status === 403) {
      expireWorkspace(exchange ? '本次跳转授权已失效。' : '本店的授权已失效。')
      return
    }
  }

  error.value = exchange ? '暂时无法进入拼团管理，请稍后重试。' : '加载失败，请稍后重试。'
  canRetry.value = true
}

async function load(pageNumber = 1, interactive = false) {
  const token = session.value?.workspaceToken
  if (!token || !coreView.value) {
    busy.value = false
    return
  }
  const selectedActivity = activityId.value
  const selectedTeam = teamId.value
  const current = restartRequest()
  retryPage = pageNumber
  const options = { token, interactive, signal: current.signal }

  try {
    if (selectedActivity && selectedTeam) {
      const result = await shopWorkspaceApi.team(selectedActivity, selectedTeam, pageNumber, options)
      if (!current.signal.aborted) team.value = result
    } else if (selectedActivity) {
      const result = await shopWorkspaceApi.activity(selectedActivity, pageNumber, options)
      if (!current.signal.aborted) activity.value = result
    } else {
      const result = await shopWorkspaceApi.activities(pageNumber, options)
      if (!current.signal.aborted) activities.value = result
    }
  } catch (failure) {
    if (!current.signal.aborted) handleFailure(failure)
  } finally {
    if (request === current) busy.value = false
  }
}

async function exchange() {
  if (launchCode === null) return
  const current = restartRequest()
  try {
    const result = await shopWorkspaceApi.exchange(launchCode, current.signal)
    if (current.signal.aborted) return
    storeWorkspaceSession(result)
    session.value = result
    launchCode = null
    await load()
  } catch (failure) {
    if (!current.signal.aborted) handleFailure(failure, true)
  } finally {
    if (request === current) busy.value = false
  }
}

function retry() {
  if (session.value) void load(retryPage, true)
  else void exchange()
}

function markNavigation(event: MouseEvent) {
  if (event.button === 0 && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey) {
    interactiveNavigation = true
  }
}

watch([activityId, teamId, workspaceView], () => {
  const interactive = interactiveNavigation
  interactiveNavigation = false
  clearData()
  request?.abort()
  error.value = ''
  void load(1, interactive)
  void nextTick(() => titleElement.value?.focus())
})

onMounted(async () => {
  const fragment = new URLSearchParams(route.hash.slice(1))
  if (route.hash) await router.replace({ hash: '', query: route.query })
  if (fragment.has('launchCode')) {
    launchCode = fragment.get('launchCode')
    storeWorkspaceSession(null)
    await exchange()
    return
  }
  session.value = restoreWorkspaceSession()
  if (session.value) await load()
  else {
    entryError.value = '当前页面没有有效的商铺会话。'
    busy.value = false
  }
})

onUnmounted(() => request?.abort())
</script>

<template>
  <header class="shop-header">
    <div class="shop-header-inner">
      <span class="shop-brand"><BrandMark /> 团一团拼团管理</span>
      <div v-if="session" class="shop-scope">
        <span>{{ session.mallName }}</span>
        <strong>{{ session.shopName }}</strong>
      </div>
    </div>
  </header>

  <main class="shop">
    <template v-if="session">
      <nav v-if="activityId" class="shop-breadcrumb" aria-label="工作区导航">
        <RouterLink :to="{ name: 'shop-workspace', query: { view: 'activity' } }" @click="markNavigation">
          <ChevronLeft :size="16" aria-hidden="true" /> 本店拼团活动
        </RouterLink>
        <template v-if="teamId">
          <ChevronRight :size="14" aria-hidden="true" />
          <RouterLink :to="{ name: 'shop-workspace', query: { activity: activityId } }" @click="markNavigation">
            活动详情
          </RouterLink>
        </template>
      </nav>

      <section v-if="session.shopEligibility === 'SUSPENDED'" class="session-notice" role="status">
        拼团资格已暂停，可查看已有活动和订单。
      </section>

      <header class="shop-title">
        <div>
          <h1 ref="titleElement" tabindex="-1">{{ title }}</h1>
          <p v-if="activity" class="shop-meta">
            <span>{{ activity.goodsNames.join('、') || '暂无商品信息' }}</span>
            <span class="shop-dates">
              <time :datetime="activity.startTime ?? undefined">{{ formatTime(activity.startTime) }}</time>
              至 <time :datetime="activity.endTime ?? undefined">{{ formatTime(activity.endTime) }}</time>
            </span>
            <span class="shop-status" :data-status="activity.status">{{ activityLabels[activity.status] ?? '状态待确认' }}</span>
          </p>
          <p v-if="team" class="shop-meta">
            <span class="technical-id">{{ team.teamId }}</span>
            <span v-if="team.virtualCompleted">虚拟成团 · {{ teamProgress(team) }}</span>
            <span v-else>成团进度 {{ teamProgress(team) }}</span>
            <span>{{ teamLabels[team.status] ?? '状态待确认' }}</span>
          </p>
        </div>
        <div class="shop-heading-actions">
          <Button v-if="coreView" variant="secondary" :disabled="busy" @click="load(page?.page ?? 1, true)">
            <RefreshCw :size="16" aria-hidden="true" /> 刷新
          </Button>
          <RouterLink
            v-if="canManage && !activityId && !creatingDaily && !campaignsView" class="button button-primary"
            :to="{ name: 'shop-workspace', query: { view: 'daily', mode: 'new' } }"
          ><Plus :size="16" aria-hidden="true" /> 新建日常拼团</RouterLink>
        </div>
      </header>

      <nav v-if="!activityId" class="shop-views" aria-label="店铺工作台导航">
        <RouterLink :to="{ name: 'shop-workspace' }" :aria-current="homeView ? 'page' : undefined">工作台</RouterLink>
        <RouterLink
          :to="{ name: 'shop-workspace', query: { view: 'activity' } }" :aria-current="coreView ? 'page' : undefined" @click="markNavigation"
        >本店拼团活动</RouterLink>
        <RouterLink
          :to="{ name: 'shop-workspace', query: { view: 'daily' } }" :aria-current="dailyView ? 'page' : undefined"
        >日常拼团</RouterLink>
        <RouterLink
          :to="{ name: 'shop-workspace', query: { view: 'campaigns' } }" :aria-current="campaignsView ? 'page' : undefined"
        >商城大促</RouterLink>
        <RouterLink
          :to="{ name: 'shop-workspace', query: { view: 'orders' } }" :aria-current="ordersView ? 'page' : undefined"
        >拼团订单</RouterLink>
      </nav>

      <ShopCampaignEnrollment v-if="campaignsView" :key="session.workspaceToken" :token="session.workspaceToken"
        :manage="canManage" @session-failure="handleFailure" />
      <ShopHome v-if="homeView" :key="session.workspaceToken" :token="session.workspaceToken" :manage="canManage" @session-failure="handleFailure" />
      <WorkbenchOrders v-if="ordersView" scope="shop" :token="session.workspaceToken" @session-failure="handleFailure" />

      <ShopDailyActivities
        v-if="dailyView" :token="session.workspaceToken" :manage="canManage" @session-failure="handleFailure"
      />

      <div v-if="error" class="shop-error" role="alert">
        <p>{{ error }}</p>
        <Button v-if="canRetry" variant="secondary" @click="retry">重试</Button>
      </div>

      <section v-if="coreView" class="shop-panel" :aria-busy="busy" :aria-label="teamId ? '参与订单' : activityId ? '组队记录' : '活动列表'">
        <div v-if="busy && !page" class="shop-state" role="status">正在加载…</div>
        <template v-if="page">
          <h2 v-if="activityId" class="shop-panel-title">{{ teamId ? '参与订单' : '组队记录' }}</h2>
          <TeamStatisticsSummary v-if="activity?.teamStatistics" :statistics="activity.teamStatistics" />
          <p v-if="page.items.length === 0" class="shop-state">
            {{ teamId ? '暂无参与订单' : activityId ? '暂无组队记录' : '本店暂未有拼团活动' }}
          </p>

          <table v-else-if="activities" class="shop-table">
            <thead><tr><th scope="col">活动名称</th><th scope="col">商品</th><th scope="col">活动时间（北京时间）</th><th scope="col">状态</th></tr></thead>
            <tbody>
              <tr v-for="item in activities.items" :key="item.activityId">
                <th scope="row">
                  <RouterLink :to="{ name: 'shop-workspace', query: { activity: item.activityId } }" class="shop-open" @click="markNavigation">{{ item.activityName }}</RouterLink>
                </th>
                <td><span class="shop-cell-label">商品</span><span>{{ item.goodsNames.join('、') || '—' }}</span></td>
                <td>
                  <span class="shop-cell-label">活动时间</span>
                  <span class="shop-dates">
                    <time :datetime="item.startTime ?? undefined">{{ formatTime(item.startTime) }}</time>
                    至 <time :datetime="item.endTime ?? undefined">{{ formatTime(item.endTime) }}</time>
                  </span>
                </td>
                <td><span class="shop-cell-label">状态</span><span class="shop-status" :data-status="item.status">{{ activityLabels[item.status] ?? '状态待确认' }}</span></td>
              </tr>
            </tbody>
          </table>

          <table v-else-if="activity" class="shop-table">
            <thead><tr><th scope="col">组队编号</th><th scope="col">成团进度</th><th scope="col">状态</th></tr></thead>
            <tbody>
              <tr v-for="item in activity.teams.items" :key="item.teamId">
                <th scope="row">
                  <RouterLink :to="{ name: 'shop-workspace', query: { activity: activityId, team: item.teamId } }" class="shop-open technical-id" @click="markNavigation">{{ item.teamId }}</RouterLink>
                </th>
                <td><span class="shop-cell-label">成团进度</span><span class="shop-count">{{ teamProgress(item) }}</span></td>
                <td><span class="shop-cell-label">状态</span>
                  <span><span class="shop-status" :data-status="item.status">{{ teamLabels[item.status] ?? '状态待确认' }}</span><span v-if="item.virtualCompleted" class="shop-virtual-group"> · 虚拟成团</span></span>
                </td>
              </tr>
            </tbody>
          </table>

          <table v-else-if="team" class="shop-table">
            <thead><tr><th scope="col">商城单号</th><th scope="col">拼团订单状态</th></tr></thead>
            <tbody>
              <tr v-for="item in team.orders.items" :key="item.outTradeNo">
                <th scope="row" class="technical-id">{{ item.outTradeNo }}</th>
                <td><span class="shop-cell-label">拼团订单状态</span><span class="shop-status" :data-status="item.status">{{ orderLabels[item.status] ?? '状态待确认' }}</span></td>
              </tr>
            </tbody>
          </table>

          <footer v-if="page.page > 1 || page.hasMore" class="shop-pagination" aria-label="列表分页">
            <span>第 {{ page.page }} 页</span>
            <Button variant="secondary" :disabled="busy || page.page <= 1" @click="load(page.page - 1, true)">上一页</Button>
            <Button variant="secondary" :disabled="busy || !page.hasMore" @click="load(page.page + 1, true)">下一页</Button>
          </footer>
        </template>
      </section>
    </template>

    <section v-else class="shop-panel shop-entry" :aria-busy="busy">
      <h1 tabindex="-1">拼团管理</h1>
      <p v-if="busy" role="status">正在验证店铺授权…</p>
      <p v-else-if="entryError" role="alert">{{ entryError }}请回商城后台重新进入拼团管理。</p>
      <template v-else-if="error">
        <p role="alert">{{ error }}</p>
        <Button v-if="canRetry" variant="secondary" @click="retry">重试</Button>
      </template>
    </section>
  </main>
</template>

<style scoped>
.shop-header { background: var(--sheet); border-bottom: 1px solid var(--border); }
.shop-header-inner,
.shop { width: min(100%, 80rem); margin-inline: auto; padding-inline: var(--page-gutter); }
.shop-header-inner { display: flex; justify-content: space-between; align-items: center; gap: .75rem 1.5rem; min-height: 4rem; padding-block: .625rem; }
.shop-brand { display: inline-flex; align-items: center; gap: .625rem; flex: none; font-weight: 650; }
.shop-scope { display: flex; align-items: baseline; gap: .25rem .75rem; flex-wrap: wrap; justify-content: end; min-width: 0; overflow-wrap: anywhere; }
.shop-scope > span { color: var(--muted-foreground); }
.shop { display: grid; gap: 1rem; padding-block: 1.75rem; }
.shop-breadcrumb { display: flex; align-items: center; gap: .375rem; flex-wrap: wrap; color: var(--muted-foreground); }
.shop-breadcrumb a { display: inline-flex; align-items: center; gap: .25rem; min-height: var(--control-height); }
.shop-breadcrumb a:hover { text-decoration: underline; }
.shop-title { display: flex; justify-content: space-between; align-items: start; gap: .5rem 1rem; }
.shop-title > div { min-width: 0; }
.shop-heading-actions { display: flex; gap: .5rem; flex-wrap: wrap; justify-content: end; }
.shop-views { display: flex; gap: .75rem; flex-wrap: wrap; border-bottom: 1px solid var(--border); }
.shop-views a { display: inline-flex; align-items: center; min-height: var(--control-height); padding: 0 .25rem; border-bottom: 2px solid transparent; color: var(--muted-foreground); }
.shop-views a[aria-current='page'] { border-bottom-color: var(--primary); color: var(--foreground); font-weight: 600; }
.shop-views a:hover { color: var(--primary); }
.shop h1 { margin: 0; font-size: var(--page-title-size); font-weight: 650; line-height: 1.35; letter-spacing: -.025em; overflow-wrap: anywhere; }
.shop-meta { display: flex; align-items: baseline; flex-wrap: wrap; column-gap: 1rem; row-gap: .25rem; margin: .375rem 0 0; color: var(--muted-foreground); overflow-wrap: anywhere; }
.shop-panel { min-width: 0; border: 1px solid var(--border); border-radius: var(--radius); background: var(--sheet); }
.shop-panel:empty { display: none; }
.shop-panel-title { margin: 0; padding: .875rem 1rem 0; font-size: 1rem; font-weight: 650; }
.shop-table { width: 100%; border-collapse: collapse; text-align: start; }
.shop-table thead { color: var(--muted-foreground); font-size: .875rem; }
.shop-table th, .shop-table td { padding: .625rem 1rem; text-align: start; vertical-align: middle; overflow-wrap: anywhere; }
.shop-table thead th { font-weight: 500; }
.shop-table tbody th { font-weight: 600; }
.shop-table tbody tr { border-top: 1px solid var(--rule); }
.shop-open { display: inline-flex; align-items: center; min-height: var(--control-height); color: var(--foreground); text-decoration: underline; text-decoration-color: var(--border); }
.shop-open:hover { text-decoration-color: var(--primary); color: var(--primary); }
.shop-dates, .shop-count { font-variant-numeric: tabular-nums; }
.shop-virtual-group { white-space: nowrap; }
.shop-dates time { display: inline-block; }
.shop-status { display: inline-flex; align-items: center; gap: .375rem; }
.shop-status::before { content: ''; width: .375rem; height: .375rem; flex: 0 0 .375rem; border-radius: 50%; background: currentColor; }
.shop-status[data-status='ACTIVE'], .shop-status[data-status='COMPLETE'] { color: var(--positive); }
.shop-status[data-status='FAIL'], .shop-status[data-status='REFUND'] { color: var(--danger); }
.shop-pagination { display: flex; flex-wrap: wrap; align-items: center; justify-content: end; gap: .5rem; padding: .75rem 1rem; border-top: 1px solid var(--rule); }
.shop-pagination > span { color: var(--muted-foreground); }
.shop-cell-label { display: none; }
.shop-state { margin: 0; padding: 1.25rem 1rem; color: var(--muted-foreground); }
.shop-error { display: flex; justify-content: space-between; align-items: center; gap: .5rem 1rem; padding: .75rem 1rem; border: 1px solid var(--danger-border); border-radius: var(--radius); background: var(--danger-surface); color: var(--danger); }
.shop-error p { margin: 0; }
.shop-entry { display: grid; justify-items: start; gap: .75rem; max-width: 38rem; padding: 1.25rem; }
.shop-entry p { margin: 0; color: var(--muted-foreground); }

@media (max-width: 650px) {
  .shop-header-inner { align-items: start; flex-direction: column; gap: .25rem; padding-block: .75rem; }
  .shop-scope { justify-content: start; }
  .shop { padding-block: 1.125rem; }
  .shop-title { flex-wrap: wrap; }
  .shop-heading-actions { justify-content: start; }
  .shop-table, .shop-table tbody, .shop-table tbody tr, .shop-table tbody th { display: block; }
  .shop-table thead { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
  .shop-table tbody tr:first-child { border-top: 0; }
  .shop-table tbody th { padding-bottom: .25rem; }
  .shop-table td { display: grid; grid-template-columns: minmax(0, 6.5rem) minmax(0, 1fr); gap: .5rem; padding-block: .25rem; }
  .shop-table td:last-child { padding-bottom: .875rem; }
  .shop-cell-label { display: block; color: var(--muted-foreground); }
}
@media (max-width: 425px) {
  .shop-views { display: grid; grid-template-columns: .8fr 1.5fr 1fr 1fr; gap: .25rem; }
  .shop-views a { justify-content: center; min-height: 44px; padding-inline: 0; font-size: .86rem; white-space: nowrap; }
}
</style>
