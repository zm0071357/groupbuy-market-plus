<script setup lang="ts">
import { PLAY_LABELS, type Submission } from '../../api/campaign'
import { describeTier, submissionStatus } from './campaignDisplay'

defineProps<{ submission: Submission }>()
</script>

<template>
  <dl class="workflow-detail">
    <div><dt>商品编号</dt><dd class="technical-id">{{ submission.goodsId }}</dd></div>
    <div><dt>报名状态</dt><dd><span class="workflow-status" :data-state="submission.status">{{ submissionStatus(submission) }}</span></dd></div>
    <div><dt>拼团方式</dt><dd>{{ PLAY_LABELS[submission.play] }}</dd></div>
    <div><dt>单团有效期</dt><dd>{{ submission.validMinutes }} 分钟</dd></div>
    <div v-if="submission.activityId"><dt>拼团活动编号</dt><dd class="technical-id">{{ submission.activityId }}</dd></div>
    <div v-if="submission.reason"><dt>处理说明</dt><dd>{{ submission.reason }}</dd></div>
  </dl>
  <div class="campaign-table-frame" role="region" aria-label="报名方案" tabindex="0">
    <table class="workflow-table">
      <caption class="sr-only">报名方案</caption>
      <thead><tr><th scope="col">成团人数</th><th scope="col">优惠条件</th><th scope="col">虚拟成团</th></tr></thead>
      <tbody>
        <tr v-for="tier in submission.tiers" :key="tier.people">
          <th scope="row">{{ tier.people }} 人</th><td>{{ describeTier(tier) }}</td>
          <td>{{ tier.minimumRealPaidCount == null ? '关闭' : `至少 ${tier.minimumRealPaidCount} 人实付` }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
