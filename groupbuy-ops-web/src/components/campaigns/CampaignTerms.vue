<script setup lang="ts">
import { activityAudienceSummary } from '../../api/audience-tags'
import { PLAY_LABELS, STRATEGY_LABELS, type Campaign } from '../../api/campaign'
import { formatWorkflowTime } from '../workflows/workflowDisplay'

defineProps<{ campaign: Campaign }>()
</script>

<template>
  <dl class="workflow-detail">
    <div><dt>报名时间</dt><dd>{{ formatWorkflowTime(campaign.enrollStart) }} 至 {{ formatWorkflowTime(campaign.enrollEnd) }}</dd></div>
    <div><dt>活动时间</dt><dd>{{ formatWorkflowTime(campaign.startAt) }} 至 {{ formatWorkflowTime(campaign.endAt) }}</dd></div>
    <div><dt>参与人群</dt><dd>{{ activityAudienceSummary(campaign) }}</dd></div>
    <div><dt>虚拟成团</dt><dd>{{ campaign.virtualGroupEnabled ? '允许店铺启用' : '关闭' }}</dd></div>
    <div><dt>开放玩法</dt><dd>{{ campaign.plays.map(play => PLAY_LABELS[play]).join('、') }}</dd></div>
    <div><dt>可选优惠</dt><dd>{{ campaign.strategies.map(strategy => STRATEGY_LABELS[strategy]).join('、') }}</dd></div>
    <div><dt>成团人数范围</dt><dd>{{ campaign.minPeople }} 至 {{ campaign.maxPeople }} 人</dd></div>
    <div><dt>单团有效期范围</dt><dd>{{ campaign.minMinutes }} 至 {{ campaign.maxMinutes }} 分钟</dd></div>
    <div v-if="campaign.description"><dt>活动说明</dt><dd>{{ campaign.description }}</dd></div>
  </dl>
</template>
