<script setup lang="ts">
import { onUnmounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { ChevronLeft } from 'lucide-vue-next'
import { errorMessage, MerchantApiError, merchantApi, type ApplicationInput } from '../../api/merchant'
import ApplicationFields from '../../components/onboarding/ApplicationFields.vue'
import { emptyApplication, forgetSubmission, markSubmissionConflict, pendingSubmission, submissionId } from '../../components/onboarding/onboarding'
import '../../components/workflows/workflows.css'
import { useSessionStore } from '../../stores/session'

const session = useSessionStore()

const router = useRouter()
const accountId = session.merchant?.id
const pending = ref(accountId === undefined ? null : pendingSubmission(accountId))
const initial = pending.value?.input ?? emptyApplication()
const busy = ref(false)
const error = ref('')
let active = true
onUnmounted(() => { active = false })

async function submit(input: ApplicationInput) {
  if (busy.value || accountId === undefined || pending.value?.conflict) return
  busy.value = true
  error.value = ''
  try {
    const key = submissionId(accountId, input)
    pending.value = pendingSubmission(accountId)
    const result = await merchantApi.createApplication(input, key)
    if (!result || !Number.isSafeInteger(result.id) || result.id < 1) {
      throw new MerchantApiError('暂时无法确认申请编号，请重试。', 200, 'INVALID_RESPONSE')
    }
    forgetSubmission(accountId)
    if (active) await router.replace({ name: 'merchant-application', params: { id: result.id } })
  } catch (failure) {
    if (failure instanceof MerchantApiError && failure.code === 'E2005') {
      markSubmissionConflict(accountId)
      pending.value = pendingSubmission(accountId)
    } else if (failure instanceof MerchantApiError && failure.status === 400 && failure.code !== 'INVALID_RESPONSE') {
      forgetSubmission(accountId)
      pending.value = null
    }
    error.value = errorMessage(failure, '申请提交失败，请稍后重试。')
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="merchant-onboarding workflow-view onboarding-workflow onboarding-editor" aria-labelledby="create-title">
    <RouterLink :to="{ name: 'merchant-applications' }" class="button button-ghost onboarding-back"><ChevronLeft :size="16" aria-hidden="true" /> 我的申请</RouterLink>
    <header class="workflow-heading">
      <div>
        <h1 id="create-title" tabindex="-1">提交入驻申请</h1>
        <p>审核通过后，团一团将登记商城。你可以在「我的商城」领取接口密钥。</p>
      </div>
    </header>
    <div class="workflow-panel workflow-panel-body">
      <template v-if="pending?.conflict">
        <p class="notice notice-error" role="alert">上次提交存在冲突。请先在我的申请中核对办理结果。</p>
        <RouterLink :to="{ name: 'merchant-applications' }" class="button button-primary">查看我的申请</RouterLink>
      </template>
      <template v-else>
        <p v-if="error" class="notice notice-error" role="alert">{{ error }}</p>
        <p v-if="pending && !busy" class="notice" role="status">上次提交结果待确认。重试将沿用本次申请的资料。</p>
        <ApplicationFields
          :initial="initial" :busy="busy" :locked="Boolean(pending)"
          :submit-label="pending ? '重试提交' : '提交申请'" @submit="submit"
        >
          <RouterLink v-if="!busy" :to="{ name: 'merchant-applications' }" class="button button-secondary">取消</RouterLink>
        </ApplicationFields>
      </template>
    </div>
  </section>
</template>
