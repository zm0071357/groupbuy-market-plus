<script setup lang="ts">
import { computed } from 'vue'
import type { WorkspaceCampaignSubmission } from '../../api/shop-campaign-enrollment'
import { enrollmentStatus, revisionStatus } from './enrollment-display'
import CampaignOfferSummary from './CampaignOfferSummary.vue'

const props = defineProps<{ submission: WorkspaceCampaignSubmission }>()
const approvedTitle = computed(() => props.submission.status === 'WITHDRAWN' ? '撤回前批准方案' : '当前批准方案')
const pendingTitle = computed(() => props.submission.approvedOffer
  ? props.submission.reviewStatus === 'PENDING' ? '待复审方案' : '最近提交方案'
  : '提交方案')
</script>

<template>
  <div class="enrollment-summary">
    <div class="enrollment-state-row">
      <span class="workflow-status" :data-state="submission.status">{{ enrollmentStatus(submission) }}</span>
      <span v-if="revisionStatus(submission)" class="enrollment-revision">{{ revisionStatus(submission) }}</span>
      <span v-if="submission.shopName || submission.merchantId">{{ submission.shopName || submission.merchantId }}</span>
      <span class="technical-id">{{ submission.skuId }}</span>
    </div>
    <p v-if="submission.reason" class="enrollment-reason">{{ submission.reason }}</p>
    <p v-if="submission.reviewReason && submission.reviewReason !== submission.reason" class="enrollment-reason">{{ submission.reviewReason }}</p>
    <div v-if="submission.approvedOffer || submission.pendingOffer" class="enrollment-offers">
      <CampaignOfferSummary v-if="submission.approvedOffer" :title="approvedTitle" :offer="submission.approvedOffer" />
      <CampaignOfferSummary v-if="submission.pendingOffer" :title="pendingTitle" :offer="submission.pendingOffer" />
    </div>
    <p v-else class="enrollment-reason">暂无可展示的报价。</p>
  </div>
</template>

<style scoped>
.enrollment-summary { display: grid; min-width: 0; gap: .75rem; }
.enrollment-state-row { display: flex; flex-wrap: wrap; align-items: baseline; gap: .25rem 1rem; overflow-wrap: anywhere; }
.enrollment-revision { color: var(--muted-foreground); }
.enrollment-reason { margin: 0; overflow-wrap: anywhere; }
.enrollment-offers { display: grid; grid-template-columns: repeat(auto-fit,minmax(min(100%,17rem),1fr)); gap: .75rem; }
</style>
