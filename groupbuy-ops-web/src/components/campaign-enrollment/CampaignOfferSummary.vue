<script setup lang="ts">
import type { WorkspaceCampaignOffer } from '../../api/shop-campaign-enrollment'
import { dailyPlayLabels } from '../../api/shop-daily'
import { formatDailyTime, money } from '../shop-daily/daily-activity-fields'
import { tierRule } from './enrollment-display'

defineProps<{ title: string; offer: WorkspaceCampaignOffer }>()
</script>

<template>
  <section class="offer-summary" :aria-label="title">
    <h4>{{ title }}</h4>
    <dl>
      <div v-if="offer.submittedAt"><dt>提交时间</dt><dd>{{ formatDailyTime(offer.submittedAt) }}</dd></div>
      <div><dt>拼团玩法</dt><dd>{{ dailyPlayLabels[offer.playType] || offer.playType }}</dd></div>
      <div><dt>单团有效期</dt><dd>{{ offer.validMinutes }} 分钟</dd></div>
      <div v-if="offer.originalPrice != null"><dt>提交时商城原价</dt><dd>{{ money(offer.originalPrice) }}</dd></div>
    </dl>
    <dl v-for="tier in offer.tiers" :key="tier.targetCount" class="offer-tier">
      <div><dt>成团人数</dt><dd>{{ tier.targetCount }} 人</dd></div>
      <div v-if="tier.targetCount > 2">
        <dt>虚拟成团</dt><dd>{{ tier.minimumRealPaidCount == null ? '关闭' : `至少 ${tier.minimumRealPaidCount} 人实付` }}</dd>
      </div>
      <div><dt>优惠规则</dt><dd>{{ tierRule(tier) }}</dd></div>
      <div><dt>{{ offer.playType === 'SKIP_GROUP' ? '最终免拼价' : '最终团员价' }}</dt>
        <dd class="offer-price">{{ money(offer.skipGroupPrice ?? tier.memberPrice) }}</dd></div>
      <div v-if="offer.playType !== 'SKIP_GROUP'"><dt>最终团长价</dt>
        <dd class="offer-price">{{ money(tier.leaderPrice ?? tier.memberPrice) }}</dd></div>
    </dl>
  </section>
</template>

<style scoped>
.offer-summary { min-width: 0; border: 1px solid var(--rule); border-radius: var(--radius); padding: .875rem; }
.offer-summary h4 { margin: 0 0 .625rem; }
.offer-summary dl { display: grid; gap: .375rem; margin: 0; }
.offer-summary dl > div { display: grid; grid-template-columns: minmax(6rem, 1fr) minmax(0, 1fr); gap: .625rem; }
.offer-summary dt { color: var(--muted-foreground); font-size: .875rem; }
.offer-summary dd { margin: 0; overflow-wrap: anywhere; }
.offer-summary .offer-tier { margin-top: .75rem; border-top: 1px solid var(--rule); padding-top: .75rem; }
.offer-price { font-variant-numeric: tabular-nums; font-weight: 650; }
</style>
