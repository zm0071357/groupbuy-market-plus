<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ChevronLeft, RefreshCw } from 'lucide-vue-next'
import BrandMark from '../../components/BrandMark.vue'
import Button from '../../components/ui/Button.vue'
import MallActivityPolicyPanel from '../../components/workbenches/MallActivityPolicyPanel.vue'
import MallAudienceTagsPanel from '../../components/workbenches/MallAudienceTagsPanel.vue'
import MallShopSelect from '../../components/workbenches/MallShopSelect.vue'
import MallSkipGroupThresholdPanel from '../../components/workbenches/MallSkipGroupThresholdPanel.vue'
import TeamStatisticsSummary from '../../components/workbenches/TeamStatisticsSummary.vue'
import WorkbenchOrders from '../../components/workbenches/WorkbenchOrders.vue'
import WorkbenchPagination from '../../components/workbenches/WorkbenchPagination.vue'
import {
  operationsWorkbench, restoreMallSession, storeMallSession,
  type MallDailyActivity, type MallWorkspaceSession, type WorkbenchCampaign, type WorkbenchShop,
  type WorkbenchSubmission, type WorkbenchTeam,
} from '../../api/operations-workbench'
import { dailyPlayLabels, dailyStatusLabels } from '../../api/shop-daily'
import { ShopWorkspaceError, type TeamStatistics, type WorkspacePage } from '../../api/shop-workspace'
import {
  campaignStatuses, dayAfter, dayStart, formatOperationsTime, isScopeExpired, operationsError,
  orderMoney, shopEligibilityLabels, submissionStatuses, teamStatuses, teamProgress,
} from '../../components/workbenches/operations-display'
import '../../components/workbenches/workbenches.css'

const route = useRoute()
const router = useRouter()
const session = shallowRef<MallWorkspaceSession | null>(null)
const ready = ref(false)
const error = ref('')
const entryError = ref('')
const busy = ref(false)
const daily = shallowRef<WorkspacePage<MallDailyActivity>>()
const dailyDetail = shallowRef<MallDailyActivity>()
const campaigns = shallowRef<WorkspacePage<WorkbenchCampaign>>()
const selectedCampaign = shallowRef<WorkbenchCampaign>()
const submissions = shallowRef<WorkspacePage<WorkbenchSubmission>>()
const shops = shallowRef<WorkspacePage<WorkbenchShop>>()
const teams = shallowRef<WorkspacePage<WorkbenchTeam>>()
const teamStatistics = shallowRef<TeamStatistics>()
const merchantFilter = ref('')
const teamStatus = ref('')
const fromDate = ref('')
const toDate = ref('')
const applied = shallowRef<{ merchantId?: string; status?: string; from?: string; to?: string }>({})
const filters = [
  { id: 'CURRENT', label: '当前活动' }, { id: 'ABNORMAL', label: '开场异常' },
  { id: 'UPCOMING', label: '即将开场' }, { id: 'ACTIVE', label: '正在售卖' }, { id: 'ALL', label: '全部' },
] as const
const dailyStatus = ref<(typeof filters)[number]['id']>('CURRENT')
let request: AbortController | undefined
let launchCode: string | null = null
let attemptedPage = 1

function query(key: string) {
  const value = route.query[key]
  return typeof value === 'string' ? value : undefined
}

const pane = computed(() => {
  const value = query('panel')
  return value === 'shops' || value === 'teams' || value === 'orders' || value === 'campaigns' || value === 'settings' ? value : 'daily'
})
const dailyId = computed(() => pane.value === 'daily' ? query('daily') : undefined)
const campaignId = computed(() => pane.value === 'campaigns' ? query('campaign') : undefined)
const teamId = computed(() => pane.value === 'teams' ? query('team') : undefined)
const merchantId = computed(() => query('merchant'))
const activityId = computed(() => query('activity'))
const page = computed(() => pane.value === 'daily' ? daily.value : pane.value === 'campaigns'
  ? campaignId.value ? submissions.value : campaigns.value : pane.value === 'shops' ? shops.value : teams.value)
const team = computed(() => teamId.value ? teams.value?.items[0] : undefined)

function location(panel: string, fields: Record<string, string | undefined> = {}) {
  return { name: 'mall-workspace', query: { panel, ...fields } }
}

function shopLabel(value: { shopName: string | null; merchantId: string }) {
  return value.shopName || value.merchantId
}

function resetRows() {
  daily.value = undefined
  dailyDetail.value = undefined
  campaigns.value = undefined
  submissions.value = undefined
  shops.value = undefined
  teams.value = undefined
  teamStatistics.value = undefined
}

function fail(failure: unknown, exchange = false) {
  if (isScopeExpired(failure)
      || (failure instanceof ShopWorkspaceError && exchange && failure.code === 'SHOP_SSO_INVALID_REQUEST')) {
    storeMallSession(null)
    session.value = null
    launchCode = null
    resetRows()
    entryError.value = '商城运营授权已失效，请回商城后台重新进入。'
    return
  }
  error.value = operationsError(failure, exchange
    ? '暂时无法进入商城运营工作台，请稍后重试。'
    : '暂时无法加载工作台数据，请稍后重试。')
}

function restart() {
  request?.abort()
  const current = new AbortController()
  request = current
  busy.value = true
  error.value = ''
  return current
}

async function load(pageNumber = 1, interactive = false) {
  if (!session.value || pane.value === 'orders' || pane.value === 'settings') {
    request?.abort()
    busy.value = false
    return
  }
  const current = restart()
  attemptedPage = pageNumber
  const options = { token: session.value.workspaceToken, signal: current.signal, interactive }
  const common = { ...applied.value, page: pageNumber, merchantId: merchantId.value ?? applied.value.merchantId }
  try {
    if (dailyId.value) {
      const data = await operationsWorkbench.dailyDetail(dailyId.value, options)
      if (!current.signal.aborted) dailyDetail.value = data
    } else if (pane.value === 'daily') {
      const data = await operationsWorkbench.daily({ ...common, status: dailyStatus.value }, options)
      if (!current.signal.aborted) daily.value = data
    } else if (pane.value === 'campaigns') {
      if (campaignId.value) {
        const data = await operationsWorkbench.submissions(campaignId.value, common, options)
        if (!current.signal.aborted) submissions.value = data
      } else {
        const data = await operationsWorkbench.campaigns({ page: pageNumber }, options)
        if (!current.signal.aborted) campaigns.value = data
      }
    } else if (pane.value === 'shops') {
      const data = await operationsWorkbench.shops({ page: pageNumber }, options)
      if (!current.signal.aborted) shops.value = data
    } else {
      const scope = { ...common, activityId: activityId.value }
      const [data, statistics] = await Promise.all([
        operationsWorkbench.teams({ ...scope, teamId: teamId.value }, options),
        teamId.value ? undefined : operationsWorkbench.teamStatistics(scope, { ...options, interactive: false }),
      ])
      if (!current.signal.aborted) {
        teams.value = data
        teamStatistics.value = statistics
      }
    }
  } catch (failure) {
    if (!current.signal.aborted) fail(failure)
  } finally {
    if (request === current) busy.value = false
  }
}

async function exchange() {
  if (launchCode === null) return
  const current = restart()
  try {
    const data = await operationsWorkbench.exchange(launchCode, current.signal)
    if (current.signal.aborted) return
    storeMallSession(data)
    session.value = data
    launchCode = null
    await load()
  } catch (failure) {
    if (!current.signal.aborted) fail(failure, true)
  } finally {
    if (request === current) busy.value = false
  }
}

function retry() {
  if (session.value) void load(attemptedPage, true)
  else void exchange()
}

function filter() {
  if (fromDate.value && toDate.value && fromDate.value > toDate.value) {
    error.value = '结束日期不能早于开始日期。'
    return
  }
  applied.value = {
    merchantId: merchantFilter.value || undefined,
    status: teamStatus.value || undefined,
    from: dayStart(fromDate.value),
    to: dayAfter(toDate.value),
  }
  if (pane.value === 'daily') daily.value = undefined
  else if (pane.value === 'campaigns') submissions.value = undefined
  else {
    teams.value = undefined
    teamStatistics.value = undefined
  }
  void load(1, true)
}

function chooseStatus(status: (typeof filters)[number]['id']) {
  dailyStatus.value = status
  if (pane.value === 'daily') daily.value = undefined
  void load(1, true)
}

watch([pane, dailyId, campaignId, teamId, merchantId, activityId], ([nextPane], [previousPane]) => {
  if (!ready.value) return
  if (nextPane === 'daily' && previousPane !== 'daily') dailyStatus.value = 'CURRENT'
  merchantFilter.value = merchantId.value ?? ''
  teamStatus.value = ''
  fromDate.value = ''
  toDate.value = ''
  applied.value = {}
  error.value = ''
  resetRows()
  void load(1, true)
})

onMounted(async () => {
  const fragment = new URLSearchParams(route.hash.slice(1))
  if (route.hash) await router.replace({ hash: '', query: route.query })
  ready.value = true
  if (fragment.has('launchCode')) {
    launchCode = fragment.get('launchCode')
    storeMallSession(null)
    await exchange()
    return
  }
  session.value = restoreMallSession()
  if (session.value) await load()
  else entryError.value = '请从商城后台进入拼团运营。'
})
onUnmounted(() => request?.abort())
</script>

<template>
  <header class="wb-header">
    <div class="wb-header-inner">
      <span class="wb-brand"><BrandMark /> 团一团拼团运营</span>
      <span v-if="session" class="wb-scope">{{ session.mallName }}</span>
    </div>
  </header>

  <main class="wb-main">
    <section v-if="!session" class="wb-panel wb-entry" :aria-busy="busy">
      <h1>商城运营工作台</h1>
      <p v-if="busy || !ready" role="status">正在核验商城运营授权…</p>
      <p v-else-if="entryError" role="alert">{{ entryError }}</p>
      <template v-else-if="error">
        <p role="alert">{{ error }}</p>
        <Button variant="secondary" @click="retry">重试</Button>
      </template>
    </section>

    <template v-else>
      <h1>商城运营工作台</h1>
      <nav class="wb-tabs" aria-label="商城运营导航">
        <RouterLink :to="location('daily')" :aria-current="pane === 'daily' || pane === 'campaigns' ? 'page' : undefined">活动</RouterLink>
        <RouterLink :to="location('shops')" :aria-current="pane === 'shops' || pane === 'teams' ? 'page' : undefined">店铺</RouterLink>
        <RouterLink :to="location('orders')" :aria-current="pane === 'orders' ? 'page' : undefined">拼团订单</RouterLink>
        <RouterLink :to="location('settings')" :aria-current="pane === 'settings' ? 'page' : undefined">经营设置</RouterLink>
      </nav>

      <nav v-if="pane === 'daily' || pane === 'campaigns'" class="wb-secondary-tabs" aria-label="活动类型">
        <RouterLink class="button button-secondary" :to="location('daily')" :aria-current="pane === 'daily' ? 'page' : undefined">日常拼团</RouterLink>
        <RouterLink class="button button-secondary" :to="location('campaigns')" :aria-current="pane === 'campaigns' ? 'page' : undefined">商城大促</RouterLink>
      </nav>

      <template v-if="pane === 'daily' && !dailyId">
        <div class="wb-controls wb-comfort" aria-label="日常活动状态">
          <Button v-for="item in filters" :key="item.id" variant="secondary"
            :aria-pressed="dailyStatus === item.id" :disabled="busy" @click="chooseStatus(item.id)">{{ item.label }}</Button>
        </div>
        <form class="wb-toolbar" aria-label="日常活动筛选" @submit.prevent="filter">
          <MallShopSelect v-if="!merchantId" v-model="merchantFilter" :token="session.workspaceToken" @session-failure="fail" />
          <RouterLink v-else class="wb-link" :to="location('daily')">查看全部店铺</RouterLink>
          <label>开始日期<input v-model="fromDate" class="field-input" type="date" /></label>
          <label>结束日期<input v-model="toDate" class="field-input" type="date" /></label>
          <Button type="submit" variant="secondary" :disabled="busy">筛选</Button>
        </form>
      </template>

      <div v-if="dailyId || campaignId || teamId || (merchantId && pane === 'orders')" class="wb-context">
        <RouterLink class="wb-link" :to="location(pane, pane === 'teams' ? { merchant: merchantId, activity: activityId } : {})">
          <ChevronLeft :size="14" aria-hidden="true" /> {{ dailyId ? '返回日常拼团' : campaignId ? '返回商城大促' : teamId ? '返回组队列表' : '查看全部订单' }}
        </RouterLink>
        <Button v-if="pane !== 'orders'" variant="secondary" :disabled="busy" @click="load(page?.page ?? 1, true)">
          <RefreshCw :size="15" aria-hidden="true" /> 刷新
        </Button>
      </div>

      <form v-if="pane === 'campaigns' && campaignId" class="wb-toolbar" aria-label="大促参与店铺筛选" @submit.prevent="filter">
        <MallShopSelect v-model="merchantFilter" :token="session.workspaceToken" @session-failure="fail" />
        <Button type="submit" variant="secondary" :disabled="busy">筛选</Button>
      </form>

      <form v-if="pane === 'teams' && !teamId" class="wb-toolbar" aria-label="组队筛选" @submit.prevent="filter">
        <MallShopSelect v-if="!merchantId" v-model="merchantFilter" :token="session.workspaceToken" @session-failure="fail" />
        <label>组队状态
          <select v-model="teamStatus" class="field-input">
            <option value="">全部状态</option>
            <option v-for="(label, key) in teamStatuses" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>
        <label>开团开始日期<input v-model="fromDate" class="field-input" type="date" /></label>
        <label>开团结束日期<input v-model="toDate" class="field-input" type="date" /></label>
        <Button type="submit" variant="secondary" :disabled="busy">筛选</Button>
      </form>

      <div v-if="error" class="wb-inline-error" role="alert">
        <p>{{ error }}</p><Button variant="secondary" @click="retry">重试</Button>
      </div>

      <WorkbenchOrders v-if="pane === 'orders'" scope="mall" :token="session.workspaceToken" :merchant-id="merchantId" :activity-id="activityId" @session-failure="fail" />

      <template v-else-if="pane === 'settings'">
        <MallActivityPolicyPanel :key="'activity-policy-' + session.mallId"
          :token="session.workspaceToken" @session-failure="fail" />
        <MallSkipGroupThresholdPanel :key="'skip-group-' + session.mallId"
          :token="session.workspaceToken" @session-failure="fail" />
        <MallAudienceTagsPanel :key="'audience-tags-' + session.mallId"
          :token="session.workspaceToken" @session-failure="fail" />
      </template>

      <template v-else-if="dailyId">
        <section class="wb-panel">
          <p v-if="busy && !dailyDetail" class="wb-state" role="status">正在加载活动…</p>
          <template v-if="dailyDetail">
            <header class="wb-panel-heading"><h2>{{ dailyDetail.name }}</h2><span class="wb-tag" :data-status="dailyDetail.status">{{ dailyStatusLabels[dailyDetail.status] }}</span></header>
            <dl class="wb-detail">
              <div><dt>所属店铺</dt><dd>{{ shopLabel(dailyDetail) }}</dd></div>
              <div><dt>商品与 SKU</dt><dd>{{ dailyDetail.goodsName }} <span class="technical-id">{{ dailyDetail.skuId }}</span></dd></div>
              <div><dt>玩法</dt><dd>{{ dailyPlayLabels[dailyDetail.playType] }}</dd></div>
              <div><dt>开场时间</dt><dd>{{ formatOperationsTime(dailyDetail.startTime) }}</dd></div>
              <div><dt>结束时间</dt><dd>{{ formatOperationsTime(dailyDetail.endTime) }}</dd></div>
              <div v-if="dailyDetail.reason"><dt>处理说明</dt><dd>{{ dailyDetail.reason }}</dd></div>
            </dl>
            <table class="wb-table">
              <caption class="sr-only">活动档位价格</caption>
              <thead><tr><th scope="col">成团人数</th><th scope="col">团员价</th><th scope="col">团长价</th><th scope="col">最低真实付款人数</th></tr></thead>
              <tbody>
                <tr v-for="tier in dailyDetail.tiers" :key="tier.targetCount">
                  <th scope="row">{{ tier.targetCount }} 人</th>
                  <td><span class="wb-mobile-label">团员价</span>{{ orderMoney(tier.memberPrice) }}</td>
                  <td><span class="wb-mobile-label">团长价</span>{{ orderMoney(tier.leaderPrice ?? tier.memberPrice) }}</td>
                  <td><span class="wb-mobile-label">最低真实付款人数</span>{{ tier.minimumRealPaidCount ?? '关闭' }}</td>
                </tr>
              </tbody>
            </table>
            <div v-if="dailyDetail.activityId" class="wb-state wb-controls">
              <RouterLink class="wb-link" :to="location('teams', { merchant: dailyDetail.merchantId, activity: dailyDetail.activityId })">查看组队</RouterLink>
              <RouterLink class="wb-link" :to="location('orders', { merchant: dailyDetail.merchantId, activity: dailyDetail.activityId })">查看订单</RouterLink>
            </div>
          </template>
        </section>
      </template>

      <section v-else class="wb-panel" :aria-busy="busy">
        <header class="wb-panel-heading">
          <h2>{{ pane === 'daily' ? '日常拼团' : pane === 'campaigns' ? campaignId ? (selectedCampaign?.id === campaignId && selectedCampaign?.name) || '大促报名与生效情况' : '商城大促'
            : pane === 'shops' ? '已参与拼团的店铺' : teamId ? '组队详情' : '拼团组队' }}</h2>
          <span v-if="pane === 'teams' && !teamId && !applied.from && !applied.to" class="wb-count">按开团时间 · 最近 7 天</span>
        </header>
        <TeamStatisticsSummary v-if="pane === 'teams' && !teamId && teamStatistics" :statistics="teamStatistics" />
        <p v-if="busy && !page" class="wb-state" role="status">正在加载记录…</p>
        <p v-else-if="page && !page.items.length" class="wb-state">暂无符合条件的记录</p>

        <table v-else-if="pane === 'daily' && daily" class="wb-table">
          <caption class="sr-only">全商城日常拼团</caption>
          <thead><tr><th scope="col">活动</th><th scope="col">店铺</th><th scope="col">商品</th><th scope="col">活动时间</th><th scope="col">状态</th></tr></thead>
          <tbody>
            <tr v-for="item in daily.items" :key="item.id">
              <th scope="row"><RouterLink class="wb-link" :to="location('daily', { daily: item.id, merchant: merchantId })">{{ item.name }}</RouterLink></th>
              <td><span class="wb-mobile-label">店铺</span>{{ shopLabel(item) }}</td>
              <td><span class="wb-mobile-label">商品</span>{{ item.goodsName || item.skuId }}</td>
              <td><span class="wb-mobile-label">活动时间</span><span>{{ formatOperationsTime(item.startTime) }} 至 {{ formatOperationsTime(item.endTime) }}</span></td>
              <td><span class="wb-mobile-label">状态</span><span class="wb-tag" :data-status="item.status">{{ dailyStatusLabels[item.status] ?? '状态待确认' }}<small v-if="item.reason"><br>{{ item.reason }}</small></span></td>
            </tr>
          </tbody>
        </table>

        <table v-else-if="pane === 'campaigns' && campaigns && !campaignId" class="wb-table">
          <caption class="sr-only">商城大促及参与情况</caption>
          <thead><tr><th scope="col">大促名称</th><th scope="col">大促时间</th><th scope="col">状态</th><th scope="col" class="wb-number">参与店铺数</th><th scope="col" class="wb-number">在售 SKU 数</th></tr></thead>
          <tbody>
            <tr v-for="item in campaigns.items" :key="item.id">
              <th scope="row"><RouterLink class="wb-link" :to="location('campaigns', { campaign: item.id })" @click="selectedCampaign = item">{{ item.name }}</RouterLink></th>
              <td><span class="wb-mobile-label">大促时间</span><span>{{ formatOperationsTime(item.startTime) }} 至 {{ formatOperationsTime(item.endTime) }}</span></td>
              <td><span class="wb-mobile-label">状态</span>{{ campaignStatuses[item.status] ?? '状态待确认' }}</td>
              <td class="wb-number"><span class="wb-mobile-label">参与店铺数</span>{{ item.participatingShops }}</td>
              <td class="wb-number"><span class="wb-mobile-label">在售 SKU 数</span>{{ item.activeSkus }}</td>
            </tr>
          </tbody>
        </table>

        <template v-else-if="pane === 'campaigns' && campaignId && submissions">
          <table class="wb-table">
            <caption class="sr-only">大促店铺与 SKU 报名</caption>
            <thead><tr><th scope="col">店铺</th><th scope="col">SKU</th><th scope="col">状态</th><th scope="col">查看拼团结果</th></tr></thead>
            <tbody>
              <tr v-for="item in submissions.items" :key="item.id">
                <th scope="row">{{ shopLabel(item) }}</th>
                <td><span class="wb-mobile-label">SKU</span><span class="technical-id">{{ item.skuId }}</span></td>
                <td><span class="wb-mobile-label">状态</span><span class="wb-tag" :data-status="item.status">{{ submissionStatuses[item.status] ?? '状态待确认' }}<small v-if="item.reason"><br>{{ item.reason }}</small></span></td>
                <td>
                  <span class="wb-mobile-label">拼团结果</span>
                  <span v-if="item.activityId" class="wb-controls">
                    <RouterLink class="wb-link" :to="location('teams', { merchant: item.merchantId, activity: item.activityId })">组队</RouterLink>
                    <RouterLink class="wb-link" :to="location('orders', { merchant: item.merchantId, activity: item.activityId })">订单</RouterLink>
                  </span>
                  <span v-else>—</span>
                </td>
              </tr>
            </tbody>
          </table>
        </template>

        <table v-else-if="pane === 'shops' && shops" class="wb-table">
          <caption class="sr-only">本商城已关联店铺</caption>
          <thead><tr><th scope="col">店铺</th><th scope="col">拼团资格</th><th scope="col" class="wb-number">在售活动</th><th scope="col" class="wb-number">拼团中组队</th><th scope="col">查看详情</th></tr></thead>
          <tbody>
            <tr v-for="item in shops.items" :key="item.merchantId">
              <th scope="row">{{ item.shopName || item.externalShopId }}<br><small class="technical-id wb-muted">{{ item.externalShopId }}</small></th>
              <td><span class="wb-mobile-label">拼团资格</span><span class="wb-tag" :data-status="item.shopEligibility">{{ shopEligibilityLabels[item.shopEligibility ?? 'UNKNOWN'] ?? '暂未确认' }}</span></td>
              <td class="wb-number"><span class="wb-mobile-label">在售活动</span>{{ item.activeActivities }}</td>
              <td class="wb-number"><span class="wb-mobile-label">拼团中组队</span>{{ item.activeTeams }}</td>
              <td><span class="wb-mobile-label">查看详情</span><span class="wb-controls">
                <RouterLink class="wb-link" :to="location('daily', { merchant: item.merchantId })">活动</RouterLink>
                <RouterLink class="wb-link" :to="location('teams', { merchant: item.merchantId })">组队</RouterLink>
                <RouterLink class="wb-link" :to="location('orders', { merchant: item.merchantId })">订单</RouterLink>
              </span></td>
            </tr>
          </tbody>
        </table>

        <dl v-else-if="pane === 'teams' && teamId && team" class="wb-detail">
          <div><dt>组队编号</dt><dd class="technical-id">{{ team.teamId }}</dd></div>
          <div><dt>店铺</dt><dd>{{ shopLabel(team) }}</dd></div>
          <div><dt>活动</dt><dd>{{ team.activityName || team.activityId }}</dd></div>
          <div><dt>{{ team.virtualCompleted ? '成团人数' : '成团进度' }}</dt><dd>{{ teamProgress(team) }}</dd></div>
          <div v-if="team.virtualCompleted"><dt>成团方式</dt><dd>虚拟成团</dd></div>
          <div><dt>组队状态</dt><dd>{{ teamStatuses[team.status] ?? '状态待确认' }}</dd></div>
          <div><dt>开团时间</dt><dd>{{ formatOperationsTime(team.startedAt) }}</dd></div>
          <div><dt>组队有效期至</dt><dd>{{ formatOperationsTime(team.endTime) }}</dd></div>
        </dl>
        <table v-else-if="pane === 'teams' && teams && !teamId" class="wb-table">
          <caption class="sr-only">商城拼团组队</caption>
          <thead><tr><th scope="col">组队编号</th><th scope="col">店铺</th><th scope="col">活动</th><th scope="col">成团进度</th><th scope="col">开团时间</th><th scope="col">状态</th></tr></thead>
          <tbody>
            <tr v-for="item in teams.items" :key="item.teamId">
              <th scope="row"><RouterLink class="wb-link technical-id" :to="location('teams', { merchant: item.merchantId, activity: item.activityId, team: item.teamId })">{{ item.teamId }}</RouterLink></th>
              <td><span class="wb-mobile-label">店铺</span>{{ shopLabel(item) }}</td>
              <td><span class="wb-mobile-label">活动</span>{{ item.activityName || item.activityId }}</td>
              <td><span class="wb-mobile-label">成团进度</span>{{ teamProgress(item) }}</td>
              <td><span class="wb-mobile-label">开团时间</span>{{ formatOperationsTime(item.startedAt) }}</td>
              <td><span class="wb-mobile-label">状态</span>
                <span>{{ teamStatuses[item.status] ?? '状态待确认' }}<span v-if="item.virtualCompleted" class="wb-muted"> · 虚拟成团</span></span>
              </td>
            </tr>
          </tbody>
        </table>
        <WorkbenchPagination v-if="page && !teamId" :page="page.page" :has-more="page.hasMore" :busy="busy" @change="load($event, true)" />
      </section>

      <WorkbenchOrders v-if="team" class="mall-team-orders" scope="mall" :token="session.workspaceToken"
        :merchant-id="team.merchantId" :activity-id="team.activityId" :team-id="team.teamId" embedded @session-failure="fail" />
    </template>
  </main>
</template>

<style scoped>
.mall-team-orders { margin-top: .85rem; }
</style>
