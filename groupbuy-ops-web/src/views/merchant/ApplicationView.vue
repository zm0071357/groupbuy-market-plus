<script setup lang="ts">
import '../../components/workflows/workflows.css'
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ChevronLeft, RefreshCw } from 'lucide-vue-next'
import { errorMessage, MerchantApiError, merchantApi, type ApplicationInput, type MallApplication } from '../../api/merchant'
import ApplicationFields from '../../components/onboarding/ApplicationFields.vue'
import { applicationStatus, formatApplicationTime } from '../../components/onboarding/onboarding'

const route = useRoute()
const id = computed(() => Number(route.params.id))
const application = ref<MallApplication | null>(null)
const loading = ref(true)
const error = ref('')
const edit = ref(false)
const editableDetails = computed((): ApplicationInput | null => {
  const row = application.value
  return row && {
    name: row.name, legalEntity: row.legalEntity ?? '', website: row.website ?? '',
    contactName: row.contactName, contactInfo: row.contactInfo,
  }
})
const editHeading = ref<HTMLElement | null>(null)
const heading = ref<HTMLElement | null>(null)
const busy = ref(false)
const actionError = ref('')
const success = ref('')
let request: AbortController | undefined

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    if (!Number.isSafeInteger(id.value) || id.value < 1) {
      error.value = '申请编号无效。'
      return
    }
    const result = await merchantApi.getApplication(id.value, current.signal)
    if (current.signal.aborted) return
    application.value = result
  } catch (failure) {
    if (!current.signal.aborted) {
      application.value = null
      error.value = errorMessage(failure, '申请详情加载失败，请重试。')
    }
  } finally {
    if (request === current) loading.value = false
  }
}

function refresh() {
  actionError.value = ''
  success.value = ''
  void load()
}

function startEdit() {
  actionError.value = ''
  success.value = ''
  edit.value = true
  void nextTick(() => editHeading.value?.focus())
}

function endEdit() {
  edit.value = false
  void nextTick(() => heading.value?.focus())
}

async function update(input: ApplicationInput) {
  const current = application.value
  if (busy.value || !current || !edit.value) return
  busy.value = true
  actionError.value = ''
  try {
    const result = await merchantApi.resubmitApplication(current.id, input, current.version)
    if (current.id !== id.value) return
    application.value = result
    success.value = '资料已补交，申请重新进入待审核。'
    endEdit()
  } catch (failure) {
    if (current.id !== id.value) return
    actionError.value = errorMessage(failure, '保存失败，请稍后重试。')
    if (failure instanceof MerchantApiError && failure.status === 409) {
      actionError.value = `${actionError.value} 请核对最新申请状态和资料后再操作。`
      endEdit()
      await load()
    }
  } finally {
    busy.value = false
  }
}

watch(id, () => {
  application.value = null
  edit.value = false
  actionError.value = ''
  success.value = ''
  void load()
}, { immediate: true })
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="merchant-onboarding workflow-view onboarding-workflow onboarding-editor" aria-labelledby="detail-title">
    <RouterLink :to="{ name: 'merchant-applications' }" class="button button-ghost onboarding-back"><ChevronLeft :size="16" aria-hidden="true" /> 我的申请</RouterLink>
    <header class="workflow-heading">
      <div>
        <h1 id="detail-title" ref="heading" tabindex="-1">申请详情</h1>
        <p v-if="application">申请编号 <span class="technical-id">{{ application.id }}</span></p>
      </div>
      <button v-if="application && !edit" type="button" class="button button-secondary" :disabled="loading || busy" @click="refresh">
        <RefreshCw :size="16" aria-hidden="true" /> 刷新
      </button>
    </header>

    <p v-if="success" class="notice notice-success" role="status">{{ success }}</p>
    <p v-if="actionError && !edit" class="notice notice-error" role="alert">{{ actionError }}</p>
    <div v-if="loading" class="workflow-panel workflow-state" role="status">正在加载申请详情</div>
    <div v-else-if="error" class="workflow-panel workflow-state">
      <p class="field-error" role="alert">{{ error }}</p>
      <button type="button" class="button button-secondary" @click="load()">重试</button>
    </div>

    <template v-else-if="application">
      <section class="workflow-panel workflow-panel-body" aria-labelledby="application-name-title">
        <div class="workflow-heading onboarding-detail-heading">
          <h2 id="application-name-title">{{ application.name }}</h2>
          <span class="workflow-status" :data-state="application.status">{{ applicationStatus(application) }}</span>
        </div>
        <p v-if="application.status === 'PENDING_REVIEW'" class="muted">审核期间，已提交的资料暂时锁定。</p>
        <p v-if="application.status === 'PENDING_ACTIVATION'" class="muted">审核已通过。平台正在确认商城登记结果。</p>
        <dl class="workflow-detail onboarding-detail-grid">
          <div><dt>商城编号</dt><dd class="technical-id">{{ application.mallId ?? (application.status === 'PENDING_ACTIVATION' ? '待登记确认' : '待审核通过后分配') }}</dd></div>
          <div><dt>更新时间（北京时间）</dt><dd><time :datetime="application.updatedAt">{{ formatApplicationTime(application.updatedAt) }}</time></dd></div>
          <div><dt>联系人</dt><dd>{{ application.contactName }}</dd></div>
          <div><dt>联系方式</dt><dd>{{ application.contactInfo }}</dd></div>
          <div><dt>商城主体</dt><dd>{{ application.legalEntity ?? '—' }}</dd></div>
          <div><dt>商城站点</dt><dd class="technical-id">{{ application.website ?? '—' }}</dd></div>
          <div v-if="application.status === 'REJECTED' && application.rejectionReason" class="onboarding-full-row rejection">
            <dt>驳回原因</dt><dd>{{ application.rejectionReason }}</dd>
          </div>
        </dl>
        <div v-if="!edit && (['REJECTED', 'ACTIVE'].includes(application.status))" class="workflow-actions onboarding-detail-actions">
          <button v-if="application.status === 'REJECTED'" type="button" class="button button-primary" @click="startEdit">补交资料</button>
          <RouterLink v-if="application.status === 'ACTIVE' && application.mallId" class="button button-primary" :to="{ name: 'developer-malls' }">
            前往我的商城
          </RouterLink>
        </div>
      </section>
      <section v-if="edit && editableDetails" class="workflow-panel workflow-panel-body onboarding-edit-panel" aria-labelledby="edit-heading">
        <h2 id="edit-heading" ref="editHeading" tabindex="-1">补交资料</h2>
        <p class="muted">补交后沿用原申请编号，平台将重新审核。</p>
        <p v-if="actionError" class="notice notice-error" role="alert">{{ actionError }}</p>
        <ApplicationFields
          :initial="editableDetails" :busy="busy" submit-label="提交补充资料" @submit="update"
        >
          <button type="button" class="button button-secondary" :disabled="busy" @click="endEdit">取消</button>
        </ApplicationFields>
      </section>
    </template>
  </section>
</template>
