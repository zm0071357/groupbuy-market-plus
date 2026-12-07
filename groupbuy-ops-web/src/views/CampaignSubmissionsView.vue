<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { RefreshCw } from 'lucide-vue-next'
import { opsApi, type CampaignSubmission, type SubmissionStatus } from '../api/ops'
import Button from '../components/ui/Button.vue'
import ConfigDialog from '../components/config/ConfigDialog.vue'
import WorkflowList from '../components/workflows/WorkflowList.vue'
import { useWorkflowList, workflowError } from '../components/workflows/useWorkflowList'
import { formatPrice, statusFilter, submissionLabels } from '../components/workflows/workflowDisplay'
import '../components/workflows/workflows.css'

const route = useRoute()
const router = useRouter()
const status = computed(() => statusFilter<SubmissionStatus>(route.query.status, submissionLabels))
const campaignId = computed(() => {
  const value = route.query.campaignId
  return typeof value === 'string' && /^[1-9]\d*$/.test(value) && Number.isSafeInteger(Number(value))
    ? Number(value) : undefined
})
const campaignFilter = ref('')
const filterError = ref('')
const { rows, cursors, loading, hasNext, error, load, previous, next } = useWorkflowList(
  (cursor, limit, signal) => opsApi.listSubmissions(cursor, limit, status.value, campaignId.value, signal),
)
const detail = ref<CampaignSubmission | null>(null)
const detailTitle = ref<HTMLHeadingElement | null>(null)
const detailLoading = ref(false)
const detailError = ref('')
const action = ref<'approve' | 'reject' | null>(null)
const reason = ref('')
const actionError = ref('')
const success = ref('')
const busy = ref(false)
let detailRequest: AbortController | undefined
let detailTrigger: HTMLElement | null = null

function applyFilters(nextStatus: SubmissionStatus | null = status.value ?? null) {
  const value = campaignFilter.value.trim()
  if (value && (!/^[1-9]\d*$/.test(value) || !Number.isSafeInteger(Number(value)))) {
    filterError.value = '请输入有效的大促编号。'
    return
  }
  filterError.value = ''
  void router.replace({ query: { status: nextStatus ?? undefined, campaignId: value || undefined } })
}

function setStatus(event: Event) {
  applyFilters(statusFilter((event.target as HTMLSelectElement).value, submissionLabels) ?? null)
}

async function showDetail(id: number, event: MouseEvent) {
  detailTrigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  detailRequest?.abort()
  const current = new AbortController()
  detailRequest = current
  detailLoading.value = true
  detailError.value = ''
  detail.value = null
  try {
    const result = await opsApi.getSubmission(id, current.signal)
    if (!current.signal.aborted) {
      detail.value = result
      await nextTick(() => detailTitle.value?.focus())
    }
  } catch (failure) {
    if (!current.signal.aborted) detailError.value = workflowError(failure, '商品报名详情加载失败，请重试。')
  } finally {
    if (detailRequest === current) detailLoading.value = false
  }
}

function closeDetail() {
  detailRequest?.abort()
  detail.value = null
  detailError.value = ''
  detailLoading.value = false
  detailTrigger?.focus()
}

function startAction(kind: 'approve' | 'reject') {
  action.value = kind
  reason.value = ''
  actionError.value = ''
  success.value = ''
}

function closeAction() {
  action.value = null
  void nextTick(() => detailTitle.value?.focus())
}

async function review() {
  const kind = action.value
  if (!detail.value || !kind || busy.value) return
  if (kind === 'reject' && !reason.value.trim()) {
    actionError.value = '请填写驳回原因。'
    return
  }
  busy.value = true
  actionError.value = ''
  try {
    detail.value = await opsApi.reviewSubmission(detail.value.id, kind, reason.value.trim())
    success.value = kind === 'approve' ? '商品审核通过，将按活动时间生效。' : '商品报名已驳回。'
    closeAction()
    void load()
  } catch (failure) {
    actionError.value = workflowError(failure, '审核失败，请核对报名状态后重试。')
  } finally {
    busy.value = false
  }
}

watch([status, campaignId], () => {
  campaignFilter.value = campaignId.value?.toString() ?? ''
  closeDetail()
  void load([0])
}, { immediate: true })
onUnmounted(() => detailRequest?.abort())
</script>

<template>
  <section class="workflow-view" aria-labelledby="submissions-title">
    <header class="workflow-heading">
      <h1 id="submissions-title">商品报名审核</h1>
      <Button variant="secondary" :disabled="loading || busy" @click="load()">
        <RefreshCw :size="15" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <p v-if="success" class="workflow-success" role="status">{{ success }}</p>
    <WorkflowList
      :loading="loading" :error="error" :count="rows.length" :page="cursors.length"
      :has-next="hasNext" empty="当前筛选下暂无商品报名"
      @retry="load()" @previous="previous" @next="next"
    >
      <template #filters>
        <form class="workflow-actions" @submit.prevent="applyFilters()">
          <label>报名状态
            <select class="field-input" :value="status ?? ''" :disabled="busy" @change="setStatus">
              <option value="">全部状态</option>
              <option v-for="(label, value) in submissionLabels" :key="value" :value="value">{{ label }}</option>
            </select>
          </label>
          <label>大促编号
            <input v-model="campaignFilter" class="field-input campaign-filter" inputmode="numeric" maxlength="16" :disabled="busy" />
          </label>
          <Button type="submit" variant="secondary" :disabled="loading || busy">筛选</Button>
          <span v-if="filterError" role="alert" class="form-error">{{ filterError }}</span>
        </form>
      </template>
      <table class="workflow-table">
        <caption class="sr-only">商品报名列表</caption>
        <thead><tr><th scope="col">商品编号</th><th scope="col" class="workflow-mobile-secondary">所属商城与店铺</th><th scope="col" class="workflow-mobile-secondary">大促编号</th><th scope="col" class="workflow-number workflow-mobile-secondary">拼团价</th><th scope="col">报名状态</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <th scope="row"><span class="workflow-identity technical-id">{{ row.goodsId }}</span></th>
            <td class="workflow-mobile-secondary"><span class="workflow-identity">{{ row.mallId }}<small>{{ row.merchantId }}</small></span></td>
            <td class="workflow-mobile-secondary">{{ row.campaignId }}</td>
            <td class="workflow-number workflow-mobile-secondary">{{ formatPrice(row.memberPrice) }}</td>
            <td><span class="workflow-status" :data-state="row.status">{{ submissionLabels[row.status] }}</span></td>
            <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="showDetail(row.id, $event)">查看详情</Button></td>
          </tr>
        </tbody>
      </table>
    </WorkflowList>
    <section v-if="detailLoading || detailError || detail" class="workflow-panel workflow-panel-body" aria-labelledby="submission-detail-title" :aria-busy="detailLoading">
      <div class="workflow-heading">
        <h2 id="submission-detail-title" ref="detailTitle" tabindex="-1">报名详情</h2>
        <Button variant="secondary" :disabled="busy" @click="closeDetail">关闭详情</Button>
      </div>
      <p v-if="detailLoading" role="status">正在加载报名详情</p>
      <p v-else-if="detailError" class="form-error" role="alert">{{ detailError }}</p>
      <template v-else-if="detail">
        <dl class="workflow-detail">
          <div><dt>大促编号</dt><dd>{{ detail.campaignId }}</dd></div>
          <div><dt>报名状态</dt><dd>{{ submissionLabels[detail.status] }}</dd></div>
          <div><dt>商城编号</dt><dd class="technical-id">{{ detail.mallId }}</dd></div>
          <div><dt>店铺编号</dt><dd class="technical-id">{{ detail.merchantId }}</dd></div>
          <div><dt>商品编号</dt><dd class="technical-id">{{ detail.goodsId }}</dd></div>
          <div><dt>拼团价</dt><dd>{{ formatPrice(detail.memberPrice) }}</dd></div>
          <div><dt>提交人</dt><dd>{{ detail.submitterId }}</dd></div>
          <div v-if="detail.activityId !== null"><dt>已发布活动编号</dt><dd>{{ detail.activityId }}</dd></div>
          <div v-if="detail.reason"><dt>{{ detail.status === 'REJECTED' ? '驳回原因' : '处理说明' }}</dt><dd>{{ detail.reason }}</dd></div>
        </dl>
        <div v-if="detail.status === 'PENDING'" class="workflow-actions">
          <Button @click="startAction('approve')">审核通过</Button>
          <Button variant="secondary" @click="startAction('reject')">驳回报名</Button>
        </div>
      </template>
    </section>
    <ConfigDialog
      v-if="action" :title="action === 'approve' ? '审核通过' : '驳回报名'"
      :description="action === 'approve' ? '审核通过的商品将在活动开始时参与拼团。' : '驳回原因将反馈给提报方。'"
      :busy="busy" @close="closeAction"
    >
      <form class="workflow-form" @submit.prevent="review">
        <label v-if="action === 'reject'" class="field-label">驳回原因
          <textarea v-model="reason" class="field-input" maxlength="500" rows="4" required :disabled="busy" />
        </label>
        <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
        <div class="workflow-actions">
          <Button type="submit" :disabled="busy">{{ busy ? '正在提交' : '确认' }}</Button>
          <Button variant="secondary" :disabled="busy" @click="closeAction">取消</Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>

<style scoped>
.campaign-filter { max-width: 11rem; }
</style>
