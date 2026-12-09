<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { RefreshCw } from 'lucide-vue-next'
import { OpsApiError, opsApi, WORKFLOW_PERMISSIONS, type ApplicationStatus, type MallApplication } from '../api/ops'
import { useSessionStore } from '../stores/session'
import ConfigDialog from '../components/config/ConfigDialog.vue'
import Button from '../components/ui/Button.vue'
import WorkflowList from '../components/workflows/WorkflowList.vue'
import { useWorkflowList, workflowError } from '../components/workflows/useWorkflowList'
import { applicationLabels, formatWorkflowTime, statusFilter } from '../components/workflows/workflowDisplay'
import '../components/workflows/workflows.css'

type Action = 'approve' | 'reject' | 'commission' | 'open'
const actions: Record<Action, { title: string; description: string }> = {
  approve: { title: '审核通过', description: '平台将分配商城编号。完成联调后，超级管理员可开通商城。' },
  reject: { title: '驳回申请', description: '驳回原因将反馈给申请人。' },
  commission: { title: '记录联调结果', description: '记录商品同步、试算和交易回调的联调结果。' },
  open: { title: '开通商城', description: '开通后，商城可以使用正式接入能力。首次开通凭证仅在本次显示。' },
}

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const canReview = computed(() => session.hasPermission(WORKFLOW_PERMISSIONS.reviewApplications))
const canOpen = computed(() => session.operator?.roles.includes('SUPER_ADMIN')
  && session.hasPermission(WORKFLOW_PERMISSIONS.openMall))
const status = computed(() => statusFilter<ApplicationStatus>(route.query.status, applicationLabels))
const { rows, cursors, loading, hasNext, error, load, previous, next } = useWorkflowList(
  (cursor, limit, signal) => opsApi.listApplications(cursor, limit, status.value, signal),
)
const detailId = ref<number | null>(null)
const detail = ref<MallApplication | null>(null)
const detailTitle = ref<HTMLHeadingElement | null>(null)
const detailLoading = ref(false)
const detailError = ref('')
const success = ref('')
const action = ref<Action | null>(null)
const notes = ref('')
const passed = ref(true)
const busy = ref(false)
const actionError = ref('')
const credential = ref<string | null>(null)
const copied = ref(false)
let detailRequest: AbortController | undefined
let detailTrigger: HTMLElement | null = null
let actionTrigger: HTMLElement | null = null

function setStatus(event: Event) {
  const value = (event.target as HTMLSelectElement).value
  void router.replace({ query: value ? { status: value } : {} })
}

async function showDetail(id: number, event?: MouseEvent) {
  if (detailId.value !== id) actionError.value = ''
  detailId.value = id
  if (event) detailTrigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  detailRequest?.abort()
  const current = new AbortController()
  detailRequest = current
  detailLoading.value = true
  detailError.value = ''
  detail.value = null
  try {
    const result = await opsApi.getApplication(id, current.signal)
    if (current.signal.aborted) return
    if (!result || result.id !== id) {
      detailError.value = '服务返回的数据格式异常，请重试。'
      return
    }
    detail.value = result
    if (event) await nextTick(() => detailTitle.value?.focus())
  } catch (failure) {
    if (!current.signal.aborted) detailError.value = workflowError(failure, '申请详情加载失败，请重试。')
  } finally {
    if (detailRequest === current) detailLoading.value = false
  }
}

async function retryDetail() {
  if (detailId.value === null) return
  await showDetail(detailId.value)
  await nextTick(() => detailTitle.value?.focus())
}

function closeDetail() {
  detailRequest?.abort()
  detailId.value = null
  detail.value = null
  detailError.value = ''
  detailLoading.value = false
  actionError.value = ''
  detailTrigger?.focus()
}

function startAction(kind: Action, event: MouseEvent) {
  actionTrigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  actionError.value = ''
  success.value = ''
  notes.value = kind === 'commission' && detail.value?.commissionPassed != null ? detail.value.commissionNote ?? '' : ''
  passed.value = detail.value?.commissionPassed ?? true
  copied.value = false
  action.value = kind
}

function closeAction() {
  if (busy.value) return
  action.value = null
  credential.value = null
  void nextTick(() => {
    if (actionTrigger?.isConnected) actionTrigger.focus()
    else detailTitle.value?.focus()
  })
}

async function submitAction() {
  const current = detail.value
  const kind = action.value
  if (!current || !kind || busy.value || credential.value) return
  if ((kind === 'reject' || kind === 'commission') && !notes.value.trim()) {
    actionError.value = kind === 'reject' ? '请填写驳回原因。' : '请填写联调说明。'
    return
  }
  busy.value = true
  actionError.value = ''
  try {
    if (kind === 'open') {
      const result = await opsApi.openApplication(current.id, current.version)
      credential.value = result.token
      success.value = result.token ? '商城已开通。' : '已确认商城开通状态。此次确认未签发新凭证。'
      await showDetail(current.id)
    } else if (kind === 'commission') {
      detail.value = await opsApi.commissionApplication(current.id, passed.value, notes.value.trim(), current.version)
      success.value = '联调结果已保存。'
    } else {
      detail.value = await opsApi.reviewApplication(current.id, kind, current.version, notes.value.trim())
      success.value = kind === 'approve' ? '入驻申请审核通过。' : '入驻申请已驳回。'
    }
    busy.value = false
    if (!credential.value) closeAction()
    void load()
  } catch (failure) {
    actionError.value = workflowError(failure, '操作失败，请核对申请状态后重试。')
    if (kind === 'open' || (failure instanceof OpsApiError && failure.code === 'E1005')) {
      await showDetail(current.id)
      busy.value = false
      closeAction()
      void load()
    }
  } finally {
    busy.value = false
  }
}

async function copyCredential() {
  if (!credential.value) return
  try {
    await navigator.clipboard.writeText(credential.value)
    copied.value = true
    actionError.value = ''
  } catch {
    actionError.value = '无法访问剪贴板，请手动复制凭证。'
  }
}

watch(status, () => { closeDetail(); void load([0]) }, { immediate: true })
onUnmounted(() => detailRequest?.abort())
</script>

<template>
  <section class="workflow-view" aria-labelledby="applications-title">
    <header class="workflow-heading">
      <h1 id="applications-title">入驻申请</h1>
      <Button variant="secondary" :disabled="loading || busy" @click="load()">
        <RefreshCw :size="15" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <p v-if="success" class="workflow-success" role="status">{{ success }}</p>
    <WorkflowList
      :loading="loading" :error="error" :count="rows.length" :page="cursors.length"
      :has-next="hasNext" empty="当前筛选下暂无入驻申请"
      @retry="load()" @previous="previous" @next="next"
    >
      <template #filters>
        <label>申请状态
          <select class="field-input" :value="status ?? ''" :disabled="busy" @change="setStatus">
            <option value="">全部状态</option>
            <option v-for="(label, value) in applicationLabels" :key="value" :value="value">{{ label }}</option>
          </select>
        </label>
      </template>
      <table class="workflow-table">
        <caption class="sr-only">商城入驻申请</caption>
        <thead><tr><th scope="col">商城</th><th scope="col" class="workflow-mobile-secondary">联系人</th><th scope="col">申请状态</th><th scope="col" class="workflow-mobile-secondary">提交时间（北京时间）</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <th scope="row">
              <span class="workflow-identity">
                {{ row.name }}
                <small class="technical-id">申请编号 {{ row.id }}</small>
                <small v-if="row.mallId" class="technical-id">商城编号 {{ row.mallId }}</small>
              </span>
            </th>
            <td class="workflow-mobile-secondary">{{ row.contactName }}</td>
            <td><span class="workflow-status" :data-state="row.status">{{ row.openingPending ? '开通结果待确认' : applicationLabels[row.status] }}</span></td>
            <td class="workflow-mobile-secondary"><time :datetime="row.createdAt">{{ formatWorkflowTime(row.createdAt) }}</time></td>
            <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="showDetail(row.id, $event)">查看详情</Button></td>
          </tr>
        </tbody>
      </table>
    </WorkflowList>
    <section v-if="detailId !== null" class="workflow-panel workflow-panel-body" aria-labelledby="application-detail-title" :aria-busy="detailLoading">
      <div class="workflow-heading">
        <h2 id="application-detail-title" ref="detailTitle" tabindex="-1">申请详情</h2>
        <Button variant="secondary" :disabled="busy" @click="closeDetail">关闭详情</Button>
      </div>
      <p v-if="actionError && !action" class="form-error" role="alert">{{ actionError }}</p>
      <p v-if="detailLoading" role="status">正在加载申请详情</p>
      <div v-else-if="detailError" class="workflow-actions">
        <p class="form-error" role="alert">申请详情加载失败。{{ detailError }}</p>
        <Button variant="secondary" :disabled="busy" @click="retryDetail">重试加载详情</Button>
      </div>
      <template v-else-if="detail">
        <dl class="workflow-detail">
          <div><dt>申请编号</dt><dd class="technical-id">{{ detail.id }}</dd></div>
          <div><dt>商城名称</dt><dd>{{ detail.name }}</dd></div>
          <div><dt>商城编号</dt><dd class="technical-id">{{ detail.mallId ?? '待审核通过后分配' }}</dd></div>
          <div><dt>申请状态</dt><dd>{{ detail.openingPending ? '开通结果待确认' : applicationLabels[detail.status] }}</dd></div>
          <div><dt>联系人</dt><dd>{{ detail.contactName }}</dd></div>
          <div><dt>联系方式</dt><dd>{{ detail.contactInfo }}</dd></div>
          <div><dt>HTTPS 回调地址</dt><dd class="technical-id">{{ detail.callbackUrl }}</dd></div>
          <div><dt>更新时间（北京时间）</dt><dd>{{ formatWorkflowTime(detail.updatedAt) }}</dd></div>
          <div v-if="detail.rejectionReason"><dt>驳回原因</dt><dd>{{ detail.rejectionReason }}</dd></div>
          <div v-if="detail.status === 'PENDING_OPEN' || detail.status === 'OPENED'">
            <dt>联调结果</dt>
            <dd>{{ detail.commissionPassed == null ? '尚未记录' : detail.commissionPassed ? '已通过' : '未通过' }}</dd>
          </div>
          <div v-if="detail.commissionPassed != null && detail.commissionNote"><dt>联调说明</dt><dd>{{ detail.commissionNote }}</dd></div>
        </dl>
        <p v-if="detail.openingPending">开通结果待确认，回调地址和联调结果暂时锁定。</p>
        <div class="workflow-actions">
          <template v-if="canReview && detail.status === 'PENDING_REVIEW'">
            <Button @click="startAction('approve', $event)">审核通过</Button>
            <Button variant="secondary" @click="startAction('reject', $event)">驳回申请</Button>
          </template>
          <template v-if="detail.status === 'PENDING_OPEN'">
            <Button v-if="canReview && !detail.openingPending" variant="secondary" @click="startAction('commission', $event)">记录联调结果</Button>
            <Button v-if="canOpen && (detail.openingPending || detail.commissionPassed)" @click="startAction('open', $event)">
              {{ detail.openingPending ? '重试开通' : '开通商城' }}
            </Button>
          </template>
        </div>
      </template>
    </section>
    <ConfigDialog
      v-if="action" :title="credential ? '商城接入凭证' : actions[action].title"
      :description="credential ? '凭证仅在本次显示，请复制并安全交付给商城接入方。' : actions[action].description"
      :busy="busy" @close="closeAction"
    >
      <form class="workflow-form" @submit.prevent="submitAction">
        <template v-if="credential">
          <label class="field-label">接入凭证<input class="field-input technical-id" :value="credential" readonly /></label>
          <p v-if="copied" role="status" class="workflow-success">凭证已复制</p>
        </template>
        <template v-else>
          <label v-if="action === 'commission'" class="field-label">联调结果
            <select v-model="passed" class="field-input">
              <option :value="true">通过</option><option :value="false">未通过</option>
            </select>
          </label>
          <label v-if="action === 'reject' || action === 'commission'" class="field-label">
            {{ action === 'reject' ? '驳回原因' : '联调说明' }}
            <textarea v-model="notes" class="field-input" rows="4" maxlength="500" required :disabled="busy" />
          </label>
        </template>
        <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
        <div class="workflow-actions">
          <template v-if="credential">
            <Button @click="copyCredential">复制凭证</Button>
            <Button variant="secondary" @click="closeAction">完成</Button>
          </template>
          <template v-else>
            <Button type="submit" :disabled="busy">{{ busy ? '正在提交' : '确认' }}</Button>
            <Button variant="secondary" :disabled="busy" @click="closeAction">取消</Button>
          </template>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>
