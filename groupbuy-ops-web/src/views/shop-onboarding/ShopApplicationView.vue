<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ChevronLeft, RefreshCw } from 'lucide-vue-next'
import { OpsApiError, opsApi, WORKFLOW_PERMISSIONS, type ShopApplication } from '../../api/ops'
import { useSessionStore } from '../../stores/session'
import ConfigDialog from '../../components/config/ConfigDialog.vue'
import Button from '../../components/ui/Button.vue'
import { workflowError } from '../../components/workflows/useWorkflowList'
import { formatWorkflowTime, shopApplicationLabels, statusFilter } from '../../components/workflows/workflowDisplay'
import '../../components/workflows/workflows.css'

type Decision = 'approve' | 'reject'
const reviewContent = {
  approve: { title: '通过并开通', description: '平台将开通商铺账号，向联系人发送邮件，并回调通知所属商城。' },
  reject: { title: '驳回申请', description: '驳回原因将反馈给所属商城，供商铺补交资料。' },
}
const reasonLimit = 500
const route = useRoute()
const session = useSessionStore()
const id = computed(() => Number(route.params.id))
const status = computed(() => statusFilter(route.query.status, shopApplicationLabels))
const canReview = computed(() => session.hasPermission(WORKFLOW_PERMISSIONS.reviewShopApplications))
const application = ref<ShopApplication | null>(null)
const loading = ref(true)
const loadError = ref('')
const reviewError = ref('')
const success = ref('')
const decision = ref<Decision | null>(null)
const reason = ref('')
const busy = ref(false)
const heading = ref<HTMLHeadingElement | null>(null)
let request: AbortController | undefined
let reviewTrigger: HTMLElement | null = null

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  loadError.value = ''
  const applicationId = id.value
  try {
    const result = await opsApi.getShopApplication(applicationId, current.signal)
    if (current.signal.aborted) return
    if (result?.applicationId !== applicationId) {
      throw new OpsApiError('返回的申请编号与当前页面不一致，请重试。', 200, 'INVALID_RESPONSE')
    }
    application.value = result
  } catch (failure) {
    if (!current.signal.aborted) {
      application.value = null
      loadError.value = workflowError(failure, '申请详情加载失败，请重试。')
    }
  } finally {
    if (request === current) loading.value = false
  }
}

function startReview(action: Decision, event: MouseEvent) {
  reviewTrigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  reviewError.value = ''
  success.value = ''
  reason.value = ''
  decision.value = action
}

function closeReview() {
  decision.value = null
  void nextTick(() => {
    if (reviewTrigger?.isConnected) reviewTrigger.focus()
    else heading.value?.focus()
  })
}

async function review() {
  const current = application.value
  const action = decision.value
  if (busy.value || !canReview.value || current?.status !== 'PENDING_REVIEW' || !action) return
  const notes = reason.value.trim()
  if (action === 'reject' && (!notes || notes.length > reasonLimit)) {
    reviewError.value = `请填写 1 至 ${reasonLimit} 个字符的驳回原因。`
    return
  }
  busy.value = true
  reviewError.value = ''
  try {
    const result = await opsApi.reviewShopApplication(current.applicationId, action, current.version, notes)
    if (current.applicationId !== id.value) return
    application.value = result
    success.value = action === 'approve' ? '申请已通过，商铺已开通。' : '申请已驳回。'
    closeReview()
  } catch (failure) {
    if (current.applicationId !== id.value) return
    reviewError.value = workflowError(failure, '审核结果暂未确认，请刷新详情后重试。')
    if (failure instanceof OpsApiError && (failure.status === 409 || failure.status === 0 || failure.status >= 500)) {
      closeReview()
      await load()
    }
  } finally {
    busy.value = false
  }
}

watch(id, () => {
  decision.value = null
  success.value = ''
  reviewError.value = ''
  application.value = null
  void load()
}, { immediate: true })
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="workflow-view" aria-labelledby="shop-application-title">
    <RouterLink
      :to="{ name: 'shop-applications', query: status ? { status } : {} }" class="workflow-list-link"
    >
      <ChevronLeft :size="16" aria-hidden="true" /> 商铺入驻
    </RouterLink>
    <header class="workflow-heading shop-detail-heading">
      <h1 id="shop-application-title" ref="heading" tabindex="-1">商铺申请详情</h1>
      <Button v-if="application" variant="secondary" :disabled="busy || loading" @click="load()">
        <RefreshCw :size="16" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <p v-if="success" class="workflow-success shop-review-feedback" role="status">{{ success }}</p>
    <p v-if="reviewError && !decision" class="form-error shop-review-feedback" role="alert">{{ reviewError }}</p>
    <section class="workflow-panel workflow-panel-body" aria-label="申请资料" :aria-busy="loading">
      <p v-if="loading" class="workflow-state" role="status">正在加载申请详情</p>
      <div v-else-if="loadError" class="workflow-state">
        <p class="form-error" role="alert">{{ loadError }}</p>
        <Button variant="secondary" @click="load()">重试</Button>
      </div>
      <template v-else-if="application">
        <div class="shop-application-identity">
          <h2>{{ application.shopName }}</h2>
          <span class="workflow-status" :data-state="application.status">{{ shopApplicationLabels[application.status] }}</span>
        </div>
        <dl class="workflow-detail">
          <div><dt>申请编号</dt><dd class="technical-id">{{ application.applicationId }}</dd></div>
          <div><dt>所属商城</dt><dd class="technical-id">{{ application.mallId }}</dd></div>
          <div><dt>商城侧商铺编号</dt><dd class="technical-id">{{ application.externalShopId }}</dd></div>
          <div v-if="application.shopAccountId">
            <dt>商铺账号编号</dt><dd class="technical-id">{{ application.shopAccountId }}</dd>
          </div>
          <div><dt>联系电话</dt><dd>{{ application.phone }}</dd></div>
          <div><dt>联系邮箱</dt><dd>{{ application.email }}</dd></div>
          <div><dt>提交时间（北京时间）</dt><dd>{{ formatWorkflowTime(application.createdAt) }}</dd></div>
          <div><dt>更新时间（北京时间）</dt><dd>{{ formatWorkflowTime(application.updatedAt) }}</dd></div>
          <div v-if="application.rejectionReason" class="shop-rejection">
            <dt>驳回原因</dt><dd>{{ application.rejectionReason }}</dd>
          </div>
        </dl>
        <div v-if="canReview && application.status === 'PENDING_REVIEW'" class="workflow-actions">
          <Button :disabled="busy" @click="startReview('approve', $event)">通过并开通</Button>
          <Button variant="secondary" :disabled="busy" @click="startReview('reject', $event)">驳回申请</Button>
        </div>
      </template>
    </section>
    <ConfigDialog
      v-if="decision" :title="reviewContent[decision].title" :description="reviewContent[decision].description"
      :busy="busy" @close="closeReview"
    >
      <form class="workflow-form" @submit.prevent="review">
        <label v-if="decision === 'reject'" class="field-label" for="shop-rejection-reason">
          驳回原因
          <textarea
            id="shop-rejection-reason" v-model="reason" class="field-input" rows="4"
            :maxlength="reasonLimit" :disabled="busy" required @input="reviewError = ''"
          />
        </label>
        <p v-if="reviewError" class="form-error" role="alert">{{ reviewError }}</p>
        <div class="workflow-actions">
          <Button type="submit" :variant="decision === 'reject' ? 'danger' : 'primary'" :disabled="busy">
            {{ busy ? '正在提交…' : decision === 'approve' ? '确认开通' : '确认驳回' }}
          </Button>
          <Button variant="secondary" :disabled="busy" @click="closeReview">取消</Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>

<style scoped>
.shop-detail-heading { margin-top: .625rem; }
.shop-application-identity { display: flex; align-items: baseline; justify-content: space-between; gap: 1rem; }
.shop-application-identity h2 { overflow-wrap: anywhere; }
.shop-review-feedback { margin: 0 0 1rem; }
.shop-rejection { grid-column: 1 / -1; }
.workflow-detail:last-child { margin-bottom: 0; }
</style>
