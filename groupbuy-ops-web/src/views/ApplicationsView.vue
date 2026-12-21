<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { RefreshCw } from 'lucide-vue-next'
import { OpsApiError, opsApi, WORKFLOW_PERMISSIONS, type ApplicationStatus, type MallApplication } from '../api/ops'
import { useSessionStore } from '../stores/session'
import ConfigDialog from '../components/config/ConfigDialog.vue'
import Button from '../components/ui/Button.vue'
import WorkflowList from '../components/workflows/WorkflowList.vue'
import { useWorkflowList, workflowError } from '../components/workflows/useWorkflowList'
import { applicationLabels, formatWorkflowTime, statusFilter } from '../components/workflows/workflowDisplay'
import '../components/workflows/workflows.css'

type Action = 'approve' | 'reject' | 'activate'
const actions: Record<Action, { title: string; description: string }> = {
  approve: { title: '审核通过', description: '请确认已核验商城主体及申请人的代表资格。通过后平台将登记商城，申请人可作为首任负责人领取密钥。' },
  reject: { title: '驳回申请', description: '驳回原因将反馈给申请人。' },
  activate: { title: '重试商城登记', description: '平台将沿用原申请及商城编号确认登记结果。' },
}

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const canReview = computed(() => session.hasPermission(WORKFLOW_PERMISSIONS.reviewApplications))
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
const busy = ref(false)
const actionError = ref('')
let detailRequest: AbortController | undefined
let detailTrigger: HTMLElement | null = null
let actionTrigger: HTMLElement | null = null

function setStatus(event: Event) {
  const value = (event.target as HTMLSelectElement).value
  const query = { ...route.query }
  delete query.applicationId
  if (value) query.status = value
  else delete query.status
  void router.replace({ query })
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

function closeDetail(clearRoute = true) {
  detailRequest?.abort()
  detailId.value = null
  detail.value = null
  detailError.value = ''
  detailLoading.value = false
  actionError.value = ''
  detailTrigger?.focus()
  if (clearRoute && route.query.applicationId) {
    const query = { ...route.query }
    delete query.applicationId
    void router.replace({ query })
  }
}

function startAction(kind: Action, event: MouseEvent) {
  actionTrigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  actionError.value = ''
  success.value = ''
  notes.value = ''
  action.value = kind
}

function closeAction() {
  if (busy.value) return
  action.value = null
  void nextTick(() => {
    if (actionTrigger?.isConnected) actionTrigger.focus()
    else detailTitle.value?.focus()
  })
}

async function submitAction() {
  const current = detail.value
  const kind = action.value
  if (!current || !kind || busy.value) return
  if (kind === 'reject' && !notes.value.trim()) {
    actionError.value = '请填写驳回原因。'
    return
  }
  busy.value = true
  actionError.value = ''
  try {
    const result = await opsApi.reviewApplication(current.id, kind === 'reject' ? 'reject' : 'approve',
      current.version, notes.value.trim())
    detail.value = result
    success.value = kind === 'reject' ? '入驻申请已驳回。'
      : result.status === 'ACTIVE' ? '商城已登记启用，首任负责人可以领取密钥。' : '审核已通过，商城登记待确认。'
    busy.value = false
    closeAction()
    void load()
  } catch (failure) {
    actionError.value = workflowError(failure, '操作失败，请核对申请状态后重试。')
    if (kind !== 'reject' || (failure instanceof OpsApiError && failure.status === 409)) {
      await showDetail(current.id)
      busy.value = false
      closeAction()
      void load()
    }
  } finally {
    busy.value = false
  }
}

watch(status, () => { closeDetail(false); void load([0]) }, { immediate: true })
watch(() => route.query.applicationId, (value, previous) => {
  if (!value && previous) closeDetail(false)
  if (typeof value !== 'string' || !/^[1-9]\d*$/.test(value)) return
  const id = Number(value)
  if (!Number.isSafeInteger(id)) return
  void showDetail(id).then(() => nextTick(() => detailTitle.value?.focus()))
}, { immediate: true })
onUnmounted(() => detailRequest?.abort())
</script>

<template>
  <section class="workflow-view onboarding-workflow" aria-labelledby="applications-title">
    <header class="workflow-heading">
      <div>
        <RouterLink v-if="route.query.workbench === '1'" class="workflow-detail-back" :to="{ name: 'workbench' }">返回运营工作台</RouterLink>
        <h1 id="applications-title">入驻申请</h1>
      </div>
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
      <table class="workflow-table onboarding-table">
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
            <td><span class="workflow-status" :data-state="row.status">{{ applicationLabels[row.status] }}</span></td>
            <td class="workflow-mobile-secondary"><time :datetime="row.createdAt">{{ formatWorkflowTime(row.createdAt) }}</time></td>
            <td class="workflow-row-action"><Button variant="ghost" :disabled="busy" @click="showDetail(row.id, $event)">查看详情</Button></td>
          </tr>
        </tbody>
      </table>
    </WorkflowList>
    <section v-if="detailId !== null" class="workflow-panel workflow-panel-body" aria-labelledby="application-detail-title" :aria-busy="detailLoading">
      <div class="workflow-heading onboarding-detail-heading">
        <h2 id="application-detail-title" ref="detailTitle" tabindex="-1">申请详情</h2>
        <Button variant="ghost" :disabled="busy" @click="closeDetail()">关闭详情</Button>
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
          <div><dt>商城编号</dt><dd class="technical-id">{{ detail.mallId ?? (detail.status === 'PENDING_ACTIVATION' ? '待登记确认' : '待审核通过后分配') }}</dd></div>
          <div><dt>申请状态</dt><dd><span class="workflow-status" :data-state="detail.status">{{ applicationLabels[detail.status] }}</span></dd></div>
          <div><dt>联系人</dt><dd>{{ detail.contactName }}</dd></div>
          <div><dt>联系方式</dt><dd>{{ detail.contactInfo }}</dd></div>
          <div><dt>商城主体</dt><dd>{{ detail.legalEntity ?? '—' }}</dd></div>
          <div><dt>商城站点</dt><dd class="technical-id">{{ detail.website ?? '—' }}</dd></div>
          <div><dt>更新时间（北京时间）</dt><dd>{{ formatWorkflowTime(detail.updatedAt) }}</dd></div>
          <div v-if="detail.rejectionReason" class="onboarding-full-row"><dt>驳回原因</dt><dd>{{ detail.rejectionReason }}</dd></div>
        </dl>
        <p v-if="detail.status === 'PENDING_ACTIVATION'" class="onboarding-activation-note">审核已通过。可沿原申请重试登记。</p>
        <div v-if="canReview && ['PENDING_REVIEW', 'PENDING_ACTIVATION'].includes(detail.status)"
          class="workflow-actions onboarding-detail-actions">
          <template v-if="detail.status === 'PENDING_REVIEW'">
            <Button variant="secondary" @click="startAction('reject', $event)">驳回申请</Button>
            <Button @click="startAction('approve', $event)">审核通过</Button>
          </template>
          <Button v-if="canReview && detail.status === 'PENDING_ACTIVATION'" @click="startAction('activate', $event)">
            重试商城登记
          </Button>
        </div>
      </template>
    </section>
    <ConfigDialog v-if="action" :title="actions[action].title" :description="actions[action].description" :busy="busy" @close="closeAction">
      <form class="workflow-form" @submit.prevent="submitAction">
        <label v-if="action === 'reject'" class="field-label">驳回原因
          <textarea v-model="notes" class="field-input" rows="4" maxlength="500" required :disabled="busy" />
        </label>
        <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
        <div class="workflow-actions onboarding-dialog-actions">
          <Button variant="secondary" :disabled="busy" @click="closeAction">取消</Button>
          <Button :variant="action === 'reject' ? 'danger' : 'primary'" type="submit" :disabled="busy">
            {{ busy ? '正在提交' : actions[action].title }}
          </Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>
