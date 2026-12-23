<script setup lang="ts">
import { activityAudienceSummary } from '../../api/audience-tags'
import { computed, nextTick, onUnmounted, ref, shallowRef, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ChevronLeft, Plus, RefreshCw } from 'lucide-vue-next'
import { STRATEGY_LABELS } from '../../api/campaign'
import { shopCampaignEnrollment, type WorkspaceCampaign, type WorkspaceCampaignOffer, type WorkspaceCampaignSubmission } from '../../api/shop-campaign-enrollment'
import { dailyPlayLabels } from '../../api/shop-daily'
import { type WorkspacePage } from '../../api/shop-workspace'
import Button from '../ui/Button.vue'
import ConfigDialog from '../config/ConfigDialog.vue'
import WorkflowList from '../workflows/WorkflowList.vue'
import { formatWorkflowTime } from '../workflows/workflowDisplay'
import { dailyFailure, isWorkspaceSessionFailure } from '../shop-daily/daily-activity-fields'
import CampaignEnrollmentEditor from './CampaignEnrollmentEditor.vue'
import CampaignSubmissionSummary from './CampaignSubmissionSummary.vue'
import { beforeCampaignOpening, enrollmentStatus, hasCurrentApproval, revisionStatus, withinEnrollment } from './enrollment-display'
import '../workflows/workflows.css'
import '../campaigns/campaigns.css'
import './campaign-enrollment.css'

const props = defineProps<{ token: string; manage: boolean }>()
const emit = defineEmits<{ sessionFailure: [failure: unknown] }>()
const route = useRoute()
const router = useRouter()
const mine = computed(() => route.query.campaignTab === 'mine')
const campaignId = computed(() => typeof route.query.campaign === 'string' ? route.query.campaign : undefined)
const campaign = shallowRef<WorkspaceCampaign>()
const campaigns = shallowRef<WorkspacePage<WorkspaceCampaign>>()
const submissions = shallowRef<WorkspacePage<WorkspaceCampaignSubmission>>()
const chosen = shallowRef<WorkspaceCampaignSubmission>()
let linkSelection: WorkspaceCampaignSubmission | undefined
const edit = shallowRef<{ item: WorkspaceCampaignSubmission | null }>()
const mutation = shallowRef<{ kind: 'withdraw' | 'offline'; item: WorkspaceCampaignSubmission }>()
const detailHeading = ref<HTMLElement>()
const notice = ref('')
const error = ref('')
const issue = ref('')
const loading = ref(false)
const busy = ref(false)
const now = ref(Date.now())
const clock = window.setInterval(() => { now.value = Date.now() }, 1000)
let request: AbortController | undefined
let writeRequest: AbortController | undefined
let returnFocus: HTMLElement | null = null

const page = computed(() => campaignId.value || mine.value ? submissions.value : campaigns.value)
const editingAllowed = computed(() => campaign.value && props.manage && withinEnrollment(campaign.value, now.value))

function link(id?: string, view = mine.value, submissionId?: string) {
  return { name: 'shop-workspace', query: {
    view: 'campaigns', campaignTab: view ? 'mine' : undefined, campaign: id, campaignSubmission: submissionId,
  } }
}

function validForEdit(item: WorkspaceCampaignSubmission) {
  return editingAllowed.value && (item.canSubmit ?? ['PENDING', 'REJECTED', 'APPROVED', 'WITHDRAWN'].includes(item.status))
}

function validForWithdraw(item: WorkspaceCampaignSubmission) {
  return campaign.value && props.manage && beforeCampaignOpening(campaign.value, now.value)
    && (item.canWithdraw ?? ['PENDING', 'APPROVED'].includes(item.status))
}

function validForOffline(item: WorkspaceCampaignSubmission) {
  return campaign.value?.status === 'PUBLISHED' && props.manage && now.value < Date.parse(campaign.value.endAt)
    && (item.canOffline ?? item.status === 'ACTIVE')
}

function feedback(failure: unknown, fallback: string) {
  if (isWorkspaceSessionFailure(failure)) emit('sessionFailure', failure)
  return dailyFailure(failure, fallback)
}

async function load(number = 1, interactive = true) {
  request?.abort()
  const current = new AbortController()
  const id = campaignId.value
  request = current
  loading.value = true
  error.value = ''
  const options = { token: props.token, signal: current.signal, interactive }
  try {
    if (id) {
      const [details, items] = await Promise.all([
        shopCampaignEnrollment.campaign(id, options), shopCampaignEnrollment.submissions(number, options, id),
      ])
      if (current.signal.aborted) return
      campaign.value = details
      submissions.value = items
      const requestedId = route.query.campaignSubmission
      if (typeof requestedId === 'string') {
        const requested = items.items.find(row => row.id === requestedId)
          ?? (linkSelection?.campaignId === id && linkSelection.id === requestedId ? linkSelection : undefined)
        if (requested) choose(requested)
      } else if (chosen.value) {
        chosen.value = items.items.find(row => row.id === chosen.value?.id) ?? chosen.value
      }
    } else if (mine.value) {
      const items = await shopCampaignEnrollment.submissions(number, options)
      if (!current.signal.aborted) submissions.value = items
    } else {
      const items = await shopCampaignEnrollment.campaigns(number, options)
      if (!current.signal.aborted) campaigns.value = items
    }
  } catch (failure) {
    if (!current.signal.aborted) error.value = feedback(failure, '大促报名加载失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

watch([mine, campaignId, () => props.token], () => {
  campaign.value = undefined
  campaigns.value = undefined
  submissions.value = undefined
  chosen.value = undefined
  edit.value = undefined
  mutation.value = undefined
  notice.value = ''
  issue.value = ''
  writeRequest?.abort()
  void load(1, false)
}, { immediate: true })

function choose(item: WorkspaceCampaignSubmission) {
  if (!campaignId.value) {
    linkSelection = item
    void router.push(link(item.campaignId, true, item.id))
    return
  }
  chosen.value = item
  edit.value = undefined
  issue.value = ''
  void nextTick(() => detailHeading.value?.focus())
}

function startEditor(item: WorkspaceCampaignSubmission | null, event: MouseEvent) {
  returnFocus = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  edit.value = { item }
  chosen.value = undefined
  issue.value = ''
  notice.value = ''
  void nextTick(() => detailHeading.value?.focus())
}

function closeEditor() {
  edit.value = undefined
  issue.value = ''
  void nextTick(() => returnFocus?.focus())
}

function startMutation(kind: 'withdraw' | 'offline', item: WorkspaceCampaignSubmission, event: MouseEvent) {
  returnFocus = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  edit.value = undefined
  mutation.value = { kind, item }
  issue.value = ''
  notice.value = ''
}

function closeMutation() {
  mutation.value = undefined
  issue.value = ''
  void nextTick(() => returnFocus?.focus())
}

async function save(input: WorkspaceCampaignOffer & { version?: number }) {
  const id = campaignId.value
  if (busy.value || !id || !edit.value || !editingAllowed.value) return
  const already = edit.value.item == null && submissions.value?.items.some(item => item.skuId === input.skuId)
  if (already) {
    issue.value = '这个 SKU 已报过本场大促，请从报名记录修改。'
    return
  }
  const current = new AbortController()
  writeRequest = current
  issue.value = ''
  busy.value = true
  try {
    const wasRevision = hasCurrentApproval(edit.value.item)
    const result = await shopCampaignEnrollment.submit(id, input, { token: props.token, signal: current.signal, interactive: true })
    if (current.signal.aborted) return
    choose(result)
    notice.value = wasRevision ? '新方案已提交复审，原批准方案继续有效。' : '报名方案已提交，等待商城审核。'
    await load(page.value?.page ?? 1)
  } catch (failure) {
    if (!current.signal.aborted) issue.value = feedback(failure, '报名提交失败，请重试。')
  } finally {
    if (writeRequest === current) busy.value = false
  }
}

async function performMutation() {
  const id = campaignId.value
  const action = mutation.value
  if (busy.value || !id || !action || !props.manage) return
  const current = new AbortController()
  writeRequest = current
  issue.value = ''
  busy.value = true
  try {
    const result = await shopCampaignEnrollment.change(id, action.item, action.kind,
      { token: props.token, signal: current.signal, interactive: true })
    if (current.signal.aborted) return
    choose(result)
    closeMutation()
    notice.value = action.kind === 'withdraw' ? '已撤回该 SKU 的报名。' : '下架请求已提交，可刷新查看状态。'
    await load(page.value?.page ?? 1)
  } catch (failure) {
    if (!current.signal.aborted) issue.value = feedback(failure, '操作失败，请重试。')
  } finally {
    if (writeRequest === current) busy.value = false
  }
}

onUnmounted(() => {
  request?.abort()
  writeRequest?.abort()
  window.clearInterval(clock)
})
</script>

<template>
  <section class="campaign-view enrollment-view" aria-label="商城大促报名">
    <nav class="enrollment-nav" aria-label="大促报名导航">
      <RouterLink :to="link(undefined, false)" :aria-current="!mine ? 'page' : undefined">可报名大促</RouterLink>
      <RouterLink :to="link(undefined, true)" :aria-current="mine ? 'page' : undefined">我的报名</RouterLink>
    </nav>
    <p v-if="notice" class="workflow-success" role="status">{{ notice }}</p>
    <RouterLink v-if="campaignId" class="enrollment-back" :to="link()">
      <ChevronLeft :size="16" aria-hidden="true" />{{ mine ? '返回我的报名' : '返回可报名大促' }}
    </RouterLink>
    <section v-if="campaign" class="workflow-panel workflow-panel-body" aria-labelledby="workspace-campaign-title">
      <div class="workflow-heading campaign-section-heading">
        <h2 id="workspace-campaign-title" class="campaign-subject">{{ campaign.name }}</h2>
        <Button v-if="editingAllowed && !edit" :disabled="busy" @click="startEditor(null, $event)">
          <Plus :size="16" aria-hidden="true" />选品报名
        </Button>
      </div>
      <dl class="workflow-detail">
        <div><dt>报名截止</dt><dd>{{ formatWorkflowTime(campaign.enrollEnd) }}</dd></div>
        <div><dt>售卖排期</dt><dd>{{ formatWorkflowTime(campaign.startAt) }} 至 {{ formatWorkflowTime(campaign.endAt) }}</dd></div>
        <div><dt>参与人群</dt><dd>{{ activityAudienceSummary(campaign) }}</dd></div>
        <div><dt>开放玩法</dt><dd>{{ campaign.plays.map(play => dailyPlayLabels[play]).join('、') }}</dd></div>
        <div><dt>可选优惠</dt><dd>{{ campaign.strategies.map(strategy => STRATEGY_LABELS[strategy]).join('、') }}</dd></div>
        <div><dt>报名范围</dt><dd>{{ campaign.minPeople }} 至 {{ campaign.maxPeople }} 人 · {{ campaign.minMinutes }} 至 {{ campaign.maxMinutes }} 分钟</dd></div>
        <div v-if="campaign.description"><dt>活动说明</dt><dd>{{ campaign.description }}</dd></div>
      </dl>
    </section>

    <section v-if="campaign && edit" class="workflow-panel workflow-panel-body" aria-labelledby="workspace-offer-title">
      <h3 id="workspace-offer-title" ref="detailHeading" tabindex="-1">{{ edit.item ? '修改报名方案' : '报名 SKU' }}</h3>
      <CampaignEnrollmentEditor :key="edit.item?.id ?? 'new'" :token="token" :campaign="campaign"
        :editing="edit.item" :busy="busy" :issue="issue" @submit="save" @cancel="closeEditor"
        @session-failure="emit('sessionFailure', $event)" />
    </section>

    <div class="workflow-heading campaign-section-heading enrollment-list-heading">
      <h3>{{ campaignId ? '本店报名记录' : mine ? '本店全部报名' : '报名中的商城大促' }}</h3>
      <Button variant="secondary" :disabled="busy || loading" @click="load(page?.page ?? 1)">
        <RefreshCw :size="16" aria-hidden="true" />刷新
      </Button>
    </div>
    <WorkflowList :loading="loading" :error="error" :count="page?.items.length ?? 0" :page="page?.page ?? 1"
      :has-next="page?.hasMore ?? false" :empty="mine || campaignId ? '暂无报名记录。' : '目前没有可报名的大促。'"
      @retry="load(page?.page ?? 1)" @next="load((page?.page ?? 1) + 1)" @previous="load(Math.max(1, (page?.page ?? 2) - 1))">
      <table v-if="campaignId || mine" class="workflow-table enrollment-table">
        <caption class="sr-only">本店大促报名</caption>
        <thead><tr><th scope="col">商品</th><th v-if="!campaignId" scope="col">大促</th>
          <th scope="col">报名状态</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
        <tbody>
          <tr v-for="item in submissions?.items" :key="item.id">
            <th scope="row"><span>{{ item.goodsName || item.skuId }}</span><small v-if="item.goodsName" class="technical-id">{{ item.skuId }}</small></th>
            <td v-if="!campaignId" data-label="大促">{{ item.campaignName || item.campaignId }}</td>
            <td data-label="报名状态">
              <span class="workflow-status" :data-state="item.status">{{ enrollmentStatus(item) }}</span>
              <small v-if="revisionStatus(item)">{{ revisionStatus(item) }}</small>
            </td>
            <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="choose(item)">查看方案</Button></td>
          </tr>
        </tbody>
      </table>
      <table v-else class="workflow-table enrollment-table">
        <caption class="sr-only">可报名的商城大促</caption>
        <thead><tr><th scope="col">大促活动</th><th scope="col">报名截止</th><th scope="col">售卖排期</th>
          <th scope="col">本店已报 SKU</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
        <tbody>
          <tr v-for="item in campaigns?.items" :key="item.id">
            <th scope="row">{{ item.name }}</th>
            <td data-label="报名截止">{{ formatWorkflowTime(item.enrollEnd) }}</td>
            <td data-label="售卖排期">{{ formatWorkflowTime(item.startAt) }} 至 {{ formatWorkflowTime(item.endAt) }}</td>
            <td data-label="本店已报 SKU">{{ item.submittedSkus ?? 0 }}</td>
            <td class="workflow-row-action"><RouterLink class="button button-secondary" :to="link(item.id, false)">查看大促</RouterLink></td>
          </tr>
        </tbody>
      </table>
    </WorkflowList>

    <section v-if="campaignId && chosen && !edit" class="workflow-panel workflow-panel-body" aria-labelledby="workspace-submission-title">
      <div class="workflow-heading campaign-section-heading">
        <h3 id="workspace-submission-title" ref="detailHeading" tabindex="-1">{{ chosen.goodsName || chosen.skuId }}</h3>
        <Button variant="secondary" :disabled="busy" @click="chosen = undefined">收起方案</Button>
      </div>
      <CampaignSubmissionSummary :submission="chosen" />
      <div class="workflow-actions campaign-form-footer">
        <Button v-if="validForEdit(chosen)" :disabled="busy" @click="startEditor(chosen, $event)">
          {{ hasCurrentApproval(chosen) ? '提交新方案' : '修改报名' }}
        </Button>
        <Button v-if="validForWithdraw(chosen)" variant="secondary" :disabled="busy" @click="startMutation('withdraw', chosen, $event)">撤回报名</Button>
        <Button v-if="validForOffline(chosen)" variant="secondary" :disabled="busy" @click="startMutation('offline', chosen, $event)">下架商品</Button>
        <RouterLink v-if="chosen.activityId" class="button button-secondary"
          :to="{ name: 'shop-workspace', query: { activity: chosen.activityId } }">查看拼团活动</RouterLink>
      </div>
    </section>

    <ConfigDialog v-if="mutation" :title="mutation.kind === 'withdraw' ? '撤回报名' : '下架商品'"
      :description="mutation.kind === 'withdraw' ? '撤回后释放该 SKU 占用的排期，并取消待复审方案。' : '下架后停止新开团和参团，本场不可重新上架。已锁单订单继续处理。'"
      :busy="busy" @close="closeMutation">
      <p v-if="issue" class="form-error" role="alert">{{ issue }}</p>
      <div class="workflow-actions">
        <Button variant="danger" :disabled="busy" @click="performMutation">{{ mutation.kind === 'withdraw' ? '确认撤回' : '确认下架' }}</Button>
        <Button variant="secondary" :disabled="busy" @click="closeMutation">取消</Button>
      </div>
    </ConfigDialog>
  </section>
</template>
