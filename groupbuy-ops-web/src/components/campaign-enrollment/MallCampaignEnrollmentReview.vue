<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { RefreshCw } from 'lucide-vue-next'
import type { Campaign } from '../../api/campaign'
import { errorMessage } from '../../api/merchant'
import { mallCampaignEnrollment, type ReviewType, type WorkspaceCampaignSubmission } from '../../api/shop-campaign-enrollment'
import type { WorkspacePage } from '../../api/shop-workspace'
import Button from '../ui/Button.vue'
import ConfigDialog from '../config/ConfigDialog.vue'
import WorkflowList from '../workflows/WorkflowList.vue'
import CampaignSubmissionSummary from './CampaignSubmissionSummary.vue'
import { enrollmentStatus, revisionStatus } from './enrollment-display'
import './campaign-enrollment.css'

const props = defineProps<{ mallId: string; campaign: Campaign; canReview: boolean; canPublish: boolean }>()
const rows = shallowRef<WorkspacePage<WorkspaceCampaignSubmission>>()
const item = shallowRef<WorkspaceCampaignSubmission>()
const reviewType = ref<ReviewType | ''>('')
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const issue = ref('')
const notice = ref('')
const reason = ref('')
const detail = ref<HTMLElement>()
const action = ref<'approve' | 'reject' | 'offline'>()
const now = ref(Date.now())
const timer = window.setInterval(() => { now.value = Date.now() }, 1000)
const canApprove = computed(() => props.canReview && props.campaign.status === 'PUBLISHED'
  && now.value < Date.parse(props.campaign.startAt)
  && (item.value?.reviewStatus === 'PENDING' || item.value?.status === 'PENDING'))
const mayOffline = computed(() => props.canPublish && props.campaign.status === 'PUBLISHED'
  && now.value < Date.parse(props.campaign.endAt) && item.value?.status === 'ACTIVE')
let request: AbortController | undefined
let returnFocus: HTMLElement | null = null

async function load(page = 1) {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const result = await mallCampaignEnrollment.submissions(props.mallId, props.campaign.id, page, reviewType.value, current.signal)
    if (current.signal.aborted) return
    rows.value = result
    if (item.value) item.value = result.items.find(row => row.id === item.value?.id) ?? item.value
  } catch (failure) {
    if (!current.signal.aborted) error.value = errorMessage(failure, '店铺报名加载失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

function select(product: WorkspaceCampaignSubmission) {
  item.value = product
  void nextTick(() => detail.value?.focus())
}

function changeFilter(value: ReviewType | '') {
  reviewType.value = value
  item.value = undefined
  rows.value = undefined
  notice.value = ''
  void load()
}

function start(next: 'approve' | 'reject' | 'offline', event: MouseEvent) {
  returnFocus = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  action.value = next
  reason.value = ''
  issue.value = ''
  notice.value = ''
}

function close() {
  action.value = undefined
  issue.value = ''
  void nextTick(() => returnFocus?.focus())
}

const actionTitle = computed(() => action.value === 'offline' ? '下架商品'
  : action.value === 'approve' ? item.value?.approvedOffer ? '通过复审' : '通过报名'
  : item.value?.approvedOffer ? '驳回复审' : '驳回报名')
const actionExplanation = computed(() => action.value === 'offline' ? '下架后停止新开团和参团，本场不可重新上架。已锁单订单继续处理。'
  : item.value?.approvedOffer ? '复审通过后才替换已批准的完整方案；驳回时原批准方案继续有效。'
  : '通过后为该 SKU 保留活动时段，开场前按已批准的价格及商城商品复核结果生效。')

async function execute() {
  if (!item.value || !action.value || busy.value) return
  if (action.value === 'reject' && !reason.value.trim()) {
    issue.value = '请填写驳回原因。'
    return
  }
  busy.value = true
  issue.value = ''
  try {
    const type = action.value
    item.value = type === 'offline'
      ? await mallCampaignEnrollment.offline(props.mallId, props.campaign.id, item.value)
      : await mallCampaignEnrollment.review(props.mallId, props.campaign.id, item.value, type === 'approve', reason.value.trim())
    notice.value = type === 'offline' ? '下架请求已处理。' : '审核结果已保存，店铺可以查看结果。'
    close()
    await load(rows.value?.page ?? 1)
    void nextTick(() => detail.value?.focus())
  } catch (failure) {
    issue.value = errorMessage(failure, '报名审核处理失败，请重试。')
  } finally {
    busy.value = false
  }
}

onMounted(() => { void load() })
onUnmounted(() => {
  request?.abort()
  window.clearInterval(timer)
})
</script>

<template>
  <section class="enrollment-view" aria-labelledby="workspace-campaign-reviews">
    <div class="workflow-heading campaign-section-heading enrollment-list-heading">
      <h2 id="workspace-campaign-reviews">{{ props.canReview ? '店铺报名审核' : '店铺报名记录' }}</h2>
      <Button variant="secondary" :disabled="loading || busy" @click="load(rows?.page ?? 1)">
        <RefreshCw :size="16" aria-hidden="true" />刷新报名
      </Button>
    </div>
    <div class="workflow-actions" aria-label="按审核类型筛选">
      <Button v-for="filter in ([['', '全部记录'], ['FIRST', '首次报名'], ['REVISION', '改价复审']] as const)"
        :key="filter[0]" :variant="reviewType === filter[0] ? 'primary' : 'secondary'"
        :aria-pressed="reviewType === filter[0]" :disabled="busy" @click="changeFilter(filter[0])">{{ filter[1] }}</Button>
    </div>
    <p v-if="notice" class="workflow-success" role="status">{{ notice }}</p>
    <WorkflowList :loading="loading" :error="error" :count="rows?.items.length ?? 0" :page="rows?.page ?? 1"
      :has-next="rows?.hasMore ?? false" empty="该筛选下暂无报名。"
      @retry="load(rows?.page ?? 1)" @next="load((rows?.page ?? 1) + 1)" @previous="load(Math.max(1, (rows?.page ?? 2) - 1))">
      <table class="workflow-table enrollment-table">
        <caption class="sr-only">新版店铺大促报名</caption>
        <thead><tr><th scope="col">商品</th><th scope="col">店铺</th><th scope="col">审核与生效状态</th>
          <th scope="col" class="workflow-row-action">操作</th></tr></thead>
        <tbody>
          <tr v-for="row in rows?.items" :key="row.id">
            <th scope="row">{{ row.goodsName || row.skuId }}<small v-if="row.goodsName" class="technical-id">{{ row.skuId }}</small></th>
            <td data-label="店铺">{{ row.shopName || row.merchantId || '—' }}</td>
            <td data-label="状态"><span class="workflow-status" :data-state="row.status">{{ enrollmentStatus(row) }}</span>
              <small v-if="revisionStatus(row)">{{ revisionStatus(row) }}</small></td>
            <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="select(row)">查看报名方案</Button></td>
          </tr>
        </tbody>
      </table>
    </WorkflowList>
    <section v-if="item" class="workflow-panel workflow-panel-body" aria-labelledby="workspace-review-detail">
      <div class="workflow-heading campaign-section-heading">
        <h3 id="workspace-review-detail" ref="detail" tabindex="-1">{{ item.goodsName || item.skuId }}</h3>
        <Button variant="secondary" :disabled="busy" @click="item = undefined">收起方案</Button>
      </div>
      <CampaignSubmissionSummary :submission="item" />
      <div v-if="canApprove || mayOffline" class="workflow-actions campaign-form-footer">
        <template v-if="canApprove">
          <Button :disabled="busy" @click="start('approve', $event)">{{ item.approvedOffer ? '通过复审' : '通过报名' }}</Button>
          <Button variant="secondary" :disabled="busy" @click="start('reject', $event)">{{ item.approvedOffer ? '驳回复审' : '驳回报名' }}</Button>
        </template>
        <Button v-if="mayOffline" variant="secondary" :disabled="busy" @click="start('offline', $event)">下架商品</Button>
      </div>
    </section>
    <ConfigDialog v-if="action" :title="actionTitle" :description="actionExplanation" :busy="busy" @close="close">
      <form class="workflow-form" @submit.prevent="execute">
        <label v-if="action === 'reject'" class="field-label">驳回原因
          <textarea v-model="reason" class="field-input" maxlength="500" rows="4" required :disabled="busy" />
        </label>
        <p v-if="issue" class="form-error" role="alert">{{ issue }}</p>
        <div class="workflow-actions">
          <Button type="submit" :variant="action === 'offline' ? 'danger' : 'primary'" :disabled="busy">{{ actionTitle }}</Button>
          <Button variant="secondary" :disabled="busy" @click="close">取消</Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>
