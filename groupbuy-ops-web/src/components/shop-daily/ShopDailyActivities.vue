<script setup lang="ts">
import { activityAudienceSummary } from '../../api/audience-tags'
import { computed, nextTick, onUnmounted, ref, shallowRef, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ChevronLeft, RefreshCw } from 'lucide-vue-next'
import { dailyPlayLabels, dailyStatusLabels, shopDailyApi, type DailyActivity, type DailyActivityInput } from '../../api/shop-daily'
import type { WorkspacePage } from '../../api/shop-workspace'
import ConfigDialog from '../config/ConfigDialog.vue'
import Button from '../ui/Button.vue'
import ShopDailyEditor from './ShopDailyEditor.vue'
import { canEditDaily, canPublishDaily, dailyFailure, formatDailyTime, isWorkspaceSessionFailure, money } from './daily-activity-fields'

const props = defineProps<{ token: string; manage: boolean }>()
const emit = defineEmits<{ sessionFailure: [failure: unknown] }>()
const route = useRoute()
const router = useRouter()
const dailyId = computed(() => typeof route.query.daily === 'string' ? route.query.daily : undefined)
const creating = computed(() => route.query.mode === 'new' && !dailyId.value)
const editing = computed(() => route.query.mode === 'edit' && Boolean(dailyId.value))
const dailyPage = shallowRef<WorkspacePage<DailyActivity>>()
const activity = shallowRef<DailyActivity>()
const heading = ref<HTMLElement>()
const errorSummary = ref<HTMLElement>()
const notice = ref('')
const error = ref('')
const endError = ref('')
const confirmingEnd = ref(false)
const loading = ref(false)
const saving = ref(false)
let request: AbortController | undefined
let interactive = false
let endTrigger: HTMLElement | undefined

function dailyLocation(daily?: string, mode?: 'new' | 'edit') {
  return { name: 'shop-workspace', query: { view: 'daily', ...(daily ? { daily } : {}), ...(mode ? { mode } : {}) } }
}

function noteNavigation(event: MouseEvent) {
  if (event.button === 0 && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey) interactive = true
}

function cancelEdit() {
  interactive = true
  void router.push(dailyLocation(dailyId.value))
}

function requestOptions(current: AbortController, active: boolean) {
  return { token: props.token, signal: current.signal, interactive: active }
}

async function reload(page = 1, active = false) {
  const id = dailyId.value
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    if (id) {
      const data = await shopDailyApi.detail(id, requestOptions(current, active))
      if (!current.signal.aborted) activity.value = data
    } else {
      const data = await shopDailyApi.list(page, requestOptions(current, active))
      if (!current.signal.aborted) dailyPage.value = data
    }
  } catch (failure) {
    if (current.signal.aborted) return
    if (isWorkspaceSessionFailure(failure)) emit('sessionFailure', failure)
    else error.value = dailyFailure(failure, '加载日常拼团失败，请稍后重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

async function change(
  operation: (options: ReturnType<typeof requestOptions>) => Promise<DailyActivity>,
  fallbackError: string,
  onSuccess: (activity: DailyActivity) => void,
  inDialog = false,
) {
  if (saving.value || !props.manage) return
  request?.abort()
  const current = new AbortController()
  request = current
  saving.value = true
  loading.value = false
  const feedback = inDialog ? endError : error
  feedback.value = ''
  notice.value = ''

  try {
    const result = await operation(requestOptions(current, true))
    if (!current.signal.aborted) onSuccess(result)
  } catch (failure) {
    if (current.signal.aborted) return
    if (isWorkspaceSessionFailure(failure)) emit('sessionFailure', failure)
    else {
      feedback.value = dailyFailure(failure, fallbackError)
      if (!inDialog) void nextTick(() => errorSummary.value?.focus())
    }
  } finally {
    if (request === current) saving.value = false
  }
}

function save(input: DailyActivityInput) {
  const current = activity.value
  void change(
    options => current ? shopDailyApi.update(current.id, input, options) : shopDailyApi.create(input, options),
    '活动配置保存失败，请核对后重试。',
    result => {
      activity.value = result
      notice.value = result.status === 'SCHEDULED' ? '排期修改已保存。' : '活动配置已保存。'
      void router.replace(dailyLocation(result.id))
    },
  )
}

function publish() {
  const current = activity.value
  if (!current) return
  void change(
    options => shopDailyApi.publish(current.id, current.version, options),
    '排期发布失败，请核对后重试。',
    result => {
      activity.value = result
      notice.value = '活动已发布，将在开场前复核商品。'
    },
  )
}

function end() {
  const current = activity.value
  if (!current) return
  void change(
    options => shopDailyApi.end(current.id, current.version, options),
    '未能提前结束，请稍后重试。',
    result => {
      activity.value = result
      confirmingEnd.value = false
      notice.value = result.status === 'ENDING' ? '结束请求已受理，请稍后刷新状态。' : '活动已结束，已有订单继续按原规则处理。'
      void nextTick(() => heading.value?.focus())
    },
    true,
  )
}

function openEndConfirmation(event: MouseEvent) {
  if (event.currentTarget instanceof HTMLElement) endTrigger = event.currentTarget
  confirmingEnd.value = true
}

function closeEndConfirmation() {
  if (saving.value) return
  confirmingEnd.value = false
  endError.value = ''
  void nextTick(() => endTrigger?.focus())
}

watch([dailyId, creating, editing], ([id, isNew]) => {
  if (activity.value?.id !== id) {
    activity.value = undefined
    notice.value = ''
  }
  saving.value = false
  if (id || isNew) dailyPage.value = undefined
  confirmingEnd.value = false
  endError.value = ''
  error.value = ''
  const active = interactive
  interactive = false
  if (!isNew) void reload(1, active)
  else {
    request?.abort()
    loading.value = false
  }
  void nextTick(() => heading.value?.focus())
}, { immediate: true })

onUnmounted(() => request?.abort())
</script>

<template>
  <div class="daily-page">
    <RouterLink v-if="dailyId || creating" :to="dailyLocation()" class="daily-back" @click="noteNavigation">
      <ChevronLeft :size="16" aria-hidden="true" /> 日常拼团列表
    </RouterLink>

    <p v-if="notice" class="daily-notice" role="status">{{ notice }}</p>
    <p v-if="error" ref="errorSummary" class="form-error" role="alert" tabindex="-1">{{ error }}</p>

    <section v-if="creating || editing" class="daily-panel" :aria-busy="loading">
      <header class="daily-heading">
        <h2 ref="heading" tabindex="-1">{{ creating ? '新建日常拼团' : '编辑日常拼团' }}</h2>
      </header>
      <p v-if="!manage" class="daily-state">当前权限仅可查看活动。</p>
      <p v-else-if="editing && loading && !activity" class="daily-state" role="status">正在加载活动配置…</p>
      <div v-else-if="editing && !activity" class="daily-state">
        <Button v-if="error" variant="secondary" @click="reload(1, true)">重新加载</Button>
      </div>
      <div v-else-if="editing && activity && !canEditDaily(activity)" class="daily-state">
        <p>当前活动状态已变化，无法修改配置。</p>
        <Button variant="secondary" @click="cancelEdit">返回详情</Button>
      </div>
      <ShopDailyEditor
        v-else :key="activity?.id ?? 'new'" :activity="activity" :token="token" :saving="saving"
        @save="save" @cancel="cancelEdit" @session-failure="emit('sessionFailure', $event)"
      />
    </section>

    <section v-else-if="dailyId" class="daily-panel" :aria-busy="loading" aria-label="日常拼团详情">
      <header class="daily-heading">
        <div>
          <h2 ref="heading" tabindex="-1">{{ activity?.name ?? '活动详情' }}</h2>
          <p v-if="activity" class="daily-meta">{{ activity.goodsName }} · {{ dailyPlayLabels[activity.playType] }}</p>
        </div>
        <div class="daily-actions">
          <Button variant="secondary" :disabled="loading || saving" @click="reload(1, true)">
            <RefreshCw :size="16" aria-hidden="true" /> 刷新
          </Button>
          <RouterLink
            v-if="manage && activity && canEditDaily(activity)" class="button button-secondary"
            :to="dailyLocation(activity.id, 'edit')" @click="noteNavigation"
          >编辑活动</RouterLink>
          <Button
            v-if="manage && activity && canPublishDaily(activity)"
            :disabled="saving || loading" @click="publish"
          >{{ activity.status === 'DRAFT' ? '发布活动' : '重新发布' }}</Button>
          <Button
            v-if="manage && activity?.status === 'ACTIVE'"
            variant="secondary" :disabled="saving || loading" @click="openEndConfirmation"
          >提前结束</Button>
        </div>
      </header>
      <p v-if="loading && !activity" class="daily-state" role="status">正在加载活动详情…</p>

      <div v-if="activity" class="daily-detail">
        <dl class="daily-detail-grid">
          <div><dt>参与人群</dt><dd>{{ activityAudienceSummary(activity) }}</dd></div>
          <div><dt>状态</dt><dd><span class="daily-status" :data-status="activity.status">{{ dailyStatusLabels[activity.status] ?? activity.status }}</span></dd></div>
          <div><dt>SKU 编号</dt><dd class="technical-id">{{ activity.skuId }}</dd></div>
          <div><dt>保存时商城原价</dt><dd>{{ money(activity.originalPrice) }}</dd></div>
          <div><dt>开场时间（北京时间）</dt><dd>{{ formatDailyTime(activity.startTime) }}</dd></div>
          <div><dt>结束时间（北京时间）</dt><dd>{{ formatDailyTime(activity.endTime) }}</dd></div>
          <div><dt>单团有效期 / 限购</dt><dd>{{ activity.validMinutes }} 分钟 / {{ activity.userLimit }} 件</dd></div>
        </dl>
        <p v-if="activity.reason" class="session-notice">{{ activity.reason }}</p>
        <ul class="daily-tiers" aria-label="活动价格">
          <li v-for="tier in activity.tiers" :key="tier.targetCount">
            <span>{{ activity.playType === 'SKIP_GROUP' ? '免拼' : tier.targetCount + ' 人团' }}</span>
            <span>团员价 <strong>{{ money(tier.memberPrice) }}</strong></span>
            <span v-if="tier.minimumRealPaidCount != null">虚拟成团 · 至少 {{ tier.minimumRealPaidCount }} 人实付</span>
            <span v-if="activity.playType !== 'SKIP_GROUP'">团长价 <strong>{{ money(tier.leaderPrice ?? tier.memberPrice) }}</strong></span>
          </li>
        </ul>
        <RouterLink
          v-if="activity.activityId" class="button button-secondary daily-result-link"
          :to="{ name: 'shop-workspace', query: { activity: activity.activityId } }"
        >查看组队和订单</RouterLink>
      </div>
    </section>

    <section v-else class="daily-panel" :aria-busy="loading" aria-label="日常拼团列表">
      <header class="daily-heading daily-list-heading">
        <Button variant="secondary" :disabled="loading" @click="reload(dailyPage?.page ?? 1, true)">
          <RefreshCw :size="16" aria-hidden="true" /> 刷新
        </Button>
      </header>
      <p v-if="loading && !dailyPage" class="daily-state" role="status">正在加载本店日常拼团…</p>
      <p v-else-if="dailyPage && !dailyPage.items.length" class="daily-state">本店还没有日常拼团。{{ manage ? '可以新建一场单 SKU 活动。' : '' }}</p>
      <table v-else-if="dailyPage" class="daily-table">
        <thead><tr><th scope="col">活动名称</th><th scope="col">SKU</th><th scope="col">开场时间（北京时间）</th><th scope="col">状态</th></tr></thead>
        <tbody>
          <tr v-for="item in dailyPage.items" :key="item.id">
            <th scope="row"><RouterLink class="daily-open" :to="dailyLocation(item.id)" @click="noteNavigation">{{ item.name }}</RouterLink></th>
            <td><span class="daily-cell-label">SKU</span>{{ item.goodsName }}</td>
            <td><span class="daily-cell-label">开场</span><time :datetime="item.startTime">{{ formatDailyTime(item.startTime) }}</time></td>
            <td><span class="daily-cell-label">状态</span><span class="daily-status" :data-status="item.status">{{ dailyStatusLabels[item.status] ?? item.status }}</span></td>
          </tr>
        </tbody>
      </table>
      <footer v-if="dailyPage && (dailyPage.page > 1 || dailyPage.hasMore)" class="daily-pagination">
        <span>第 {{ dailyPage.page }} 页</span>
        <Button variant="secondary" :disabled="loading || dailyPage.page <= 1" @click="reload(dailyPage.page - 1, true)">上一页</Button>
        <Button variant="secondary" :disabled="loading || !dailyPage.hasMore" @click="reload(dailyPage.page + 1, true)">下一页</Button>
      </footer>
    </section>

    <ConfigDialog
      v-if="confirmingEnd" title="提前结束活动"
      description="结束后停止新的开团和参团。已有订单会继续按现有规则处理。"
      :busy="saving" @close="closeEndConfirmation"
    >
      <form class="daily-end-form" @submit.prevent="end">
        <p v-if="endError" class="form-error" role="alert">{{ endError }}</p>
        <div class="daily-actions">
          <Button variant="secondary" :disabled="saving" @click="closeEndConfirmation">取消</Button>
          <Button variant="danger" type="submit" :disabled="saving">{{ saving ? '正在处理…' : '确认结束' }}</Button>
        </div>
      </form>
    </ConfigDialog>
  </div>
</template>

<style scoped>
.daily-page { display: grid; min-width: 0; gap: .75rem; }
.daily-page :is(h2,p) { overflow-wrap: anywhere; }
.daily-panel { min-width: 0; border: 1px solid var(--border); border-radius: var(--radius); background: var(--sheet); }
.daily-heading { display: flex; justify-content: space-between; align-items: start; flex-wrap: wrap; gap: .5rem 1rem; padding: 1rem 1.125rem; }
.daily-heading h2 { font-size: 1.125rem; margin: 0; font-weight: 650; }
.daily-heading .daily-meta { margin: .25rem 0 0; color: var(--muted-foreground); }
.daily-list-heading { justify-content: end; }
.daily-back, .daily-open { display: inline-flex; align-items: center; gap: .25rem; width: fit-content; min-height: var(--control-height); }
.daily-open { text-decoration: underline; text-decoration-color: var(--border); }
.daily-open:hover, .daily-back:hover { color: var(--primary); text-decoration: underline; }
.daily-actions, .daily-pagination { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; }
.daily-pagination { justify-content: end; padding: .75rem 1rem; border-top: 1px solid var(--rule); }
.daily-state { padding: 1.125rem; margin: 0; color: var(--muted-foreground); }
.daily-notice { margin: 0; border: 1px solid var(--border); padding: .625rem .75rem; border-radius: var(--radius); background: var(--sheet); color: var(--positive); }
.daily-table { width: 100%; border-collapse: collapse; }
.daily-table th, .daily-table td { padding: .625rem 1.125rem; text-align: start; overflow-wrap: anywhere; }
.daily-table thead th { font-size: .875rem; font-weight: 500; color: var(--muted-foreground); }
.daily-table tbody tr { border-top: 1px solid var(--rule); }
.daily-cell-label { display: none; }
.daily-status { display: inline-flex; align-items: center; gap: .375rem; width: fit-content; }
.daily-status::before { content: ''; width: .375rem; height: .375rem; flex: 0 0 .375rem; border-radius: 50%; background: currentColor; }
.daily-status[data-status='ACTIVE'] { color: var(--positive); }
.daily-status[data-status='FAILED'], .daily-status[data-status='RESCHEDULE_REQUIRED'] { color: var(--danger); }
.daily-detail { display: grid; padding: 0 1.125rem 1.125rem; gap: .875rem; min-width: 0; }
.daily-detail-grid { display: grid; grid-template-columns: repeat(3,minmax(0,1fr)); gap: .75rem 1.125rem; margin: 0; padding: .875rem 0; border-block: 1px solid var(--rule); }
.daily-detail-grid dt, .daily-detail-grid dd { overflow-wrap: anywhere; margin: 0; }
.daily-detail-grid dt { color: var(--muted-foreground); font-size: .875rem; }
.daily-tiers { list-style: none; padding: 0; margin: 0; }
.daily-tiers li { display: flex; gap: .375rem 1rem; flex-wrap: wrap; padding-block: .5rem; }
.daily-tiers li + li { border-top: 1px solid var(--rule); }
.daily-result-link { justify-self: start; }
.daily-end-form { display: grid; gap: .75rem; }
.daily-end-form .daily-actions { justify-content: end; }
@media (max-width: 650px) {
  .daily-heading, .daily-detail, .daily-state { padding-inline: .875rem; }
  .daily-detail-grid { grid-template-columns: repeat(2,minmax(0,1fr)); }
  .daily-table, .daily-table tbody, .daily-table tbody tr, .daily-table tbody th { display: block; }
  .daily-table thead { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
  .daily-table th, .daily-table td { padding-inline: .875rem; }
  .daily-table tbody th { padding-bottom: .25rem; }
  .daily-table td { display: grid; grid-template-columns: 5rem minmax(0,1fr); gap: .5rem; padding-block: .25rem; }
  .daily-table td:last-child { padding-bottom: .75rem; }
  .daily-cell-label { display: block; color: var(--muted-foreground); }
}
</style>
