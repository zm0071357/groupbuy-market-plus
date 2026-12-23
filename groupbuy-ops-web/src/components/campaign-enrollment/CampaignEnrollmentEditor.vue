<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { STRATEGY_LABELS, type Strategy } from '../../api/campaign'
import { shopCampaignEnrollment, type WorkspaceCampaign, type WorkspaceCampaignOffer, type WorkspaceCampaignSubmission, type WorkspaceCampaignTier } from '../../api/shop-campaign-enrollment'
import { dailyPlayLabels, type DailyPlay, type ShopSku } from '../../api/shop-daily'
import { type WorkspaceRequest } from '../../api/shop-workspace'
import { isDiscountRate, requiresThreshold } from '../campaigns/campaignDisplay'
import { estimatePrice, isPrice, money, type PricingRule } from '../shop-daily/daily-activity-fields'
import ShopDailySkuPicker from '../shop-daily/ShopDailySkuPicker.vue'
import Button from '../ui/Button.vue'
import { hasCurrentApproval } from './enrollment-display'

const props = defineProps<{
  token: string
  campaign: WorkspaceCampaign
  editing?: WorkspaceCampaignSubmission | null
  busy: boolean
  issue: string
}>()
const emit = defineEmits<{
  submit: [input: WorkspaceCampaignOffer & { version?: number }]
  cancel: []
  sessionFailure: [failure: unknown]
}>()

interface DraftTier {
  key: number
  targetCount: number | ''
  memberPrice: string
  leaderPrice: string
  minimumRealPaidCount: number | ''
  strategy: Strategy
  amount: string
  threshold: string
}

const source = props.editing?.pendingOffer ?? props.editing?.approvedOffer
const defaultPlay = props.campaign.plays[0] ?? 'ORDINARY'
const defaultStrategy = props.campaign.strategies.includes('N') ? 'N' : props.campaign.strategies[0] ?? 'N'
const playType = ref<DailyPlay>(source?.playType ?? defaultPlay)
const duration = ref<number | ''>(source?.validMinutes ?? props.campaign.minMinutes)
const selected = ref<ShopSku | null>(props.editing ? {
  skuId: props.editing.skuId, name: props.editing.goodsName || props.editing.skuId,
  originalPrice: source?.originalPrice ?? '', status: 'SELLABLE',
} : null)
const error = ref('')
const ladder = computed(() => playType.value === 'LADDER')
const skip = computed(() => playType.value === 'SKIP_GROUP')
const minPeople = computed(() => skip.value ? 1 : Math.max(props.campaign.minPeople, 2))
const maxPeople = computed(() => skip.value ? 1 : props.campaign.maxPeople)
const maxTiers = computed(() => Math.min(10, maxPeople.value - minPeople.value + 1))
let tierId = 0

function newTier(i = 0, previous?: WorkspaceCampaignTier): DraftTier {
  return {
    key: ++tierId,
    targetCount: previous?.targetCount ?? minPeople.value + i,
    memberPrice: String(previous?.memberPrice ?? ''),
    leaderPrice: String(previous?.leaderPrice ?? ''),
    minimumRealPaidCount: previous?.minimumRealPaidCount ?? '',
    strategy: previous?.strategy ?? defaultStrategy,
    amount: String(previous?.amount ?? ''),
    threshold: String(previous?.threshold ?? ''),
  }
}

const tiers = ref(source?.tiers.length
  ? source.tiers.map((tier, i) => newTier(i, tier))
  : Array.from({ length: ladder.value ? 2 : 1 }, (_, i) => newTier(i)))

watch(playType, () => {
  if (!ladder.value) tiers.value.splice(1)
  if (ladder.value && tiers.value.length === 1) tiers.value.push(newTier(1))
  tiers.value.forEach((tier, i) => {
    if (!Number.isInteger(tier.targetCount) || Number(tier.targetCount) < minPeople.value || Number(tier.targetCount) > maxPeople.value
      || (ladder.value && i > 0 && Number(tier.targetCount) <= Number(tiers.value[i - 1]?.targetCount))) {
      tier.targetCount = minPeople.value + i
    }
    if (skip.value) tier.leaderPrice = ''
  })
  error.value = ''
})

const previewRule: Record<Strategy, PricingRule> = {
  ZJ: 'REDUCTION', MJ: 'FULL_REDUCTION', ZK: 'DISCOUNT', MZK: 'FULL_DISCOUNT', N: 'FIXED',
}
const ratio = /^\d+(\.\d{1,4})?$/

function search(keyword: string, cursor: string | null, options: WorkspaceRequest) {
  return shopCampaignEnrollment.search(props.campaign.id, keyword, cursor, options)
}

function applyPreview(tier: DraftTier) {
  if (!selected.value) return
  const value = isDiscountRate(tier.strategy) ? (Number(tier.amount) * 100).toFixed(2) : tier.amount
  const result = estimatePrice(selected.value.originalPrice, previewRule[tier.strategy], value, tier.threshold)
  if (result) {
    tier.memberPrice = result
    error.value = ''
  } else {
    error.value = '请填写有效的优惠参数后再试算。'
  }
}

function save() {
  if (props.busy) return
  error.value = ''
  if (!selected.value) {
    error.value = '请先选择一个本店可售的 SKU。'
    return
  }
  if (!props.campaign.plays.includes(playType.value)) {
    error.value = '请选择本场大促开放的玩法。'
    return
  }
  if (!Number.isSafeInteger(duration.value) || Number(duration.value) < props.campaign.minMinutes || Number(duration.value) > props.campaign.maxMinutes) {
    error.value = '单团有效期须在本场允许的范围内。'
    return
  }
  if (ladder.value && (tiers.value.length < 2 || tiers.value.length > maxTiers.value)) {
    error.value = '阶梯团须至少配置两档，人数不能超出本场范围。'
    return
  }
  const validated: WorkspaceCampaignTier[] = []
  for (const tier of tiers.value) {
    const prefix = ladder.value ? '第 ' + (validated.length + 1) + ' 档' : ''
    const people = Number(tier.targetCount)
    const prior = validated.at(-1)
    if (!Number.isSafeInteger(tier.targetCount) || people < minPeople.value || people > maxPeople.value
      || (prior && people <= prior.targetCount)) {
      error.value = prefix + '成团人数须在活动范围内，阶梯人数须逐档增加。'
      return
    }
    if (!isPrice(tier.memberPrice) || (prior && Number(tier.memberPrice) >= Number(prior.memberPrice))) {
      error.value = prefix + '请填写有效的团员价，阶梯团员价须逐档降低。'
      return
    }
    if (tier.leaderPrice && (!isPrice(tier.leaderPrice) || Number(tier.leaderPrice) > Number(tier.memberPrice))) {
      error.value = prefix + '团长价须为正数且不高于团员价。'
      return
    }
    if (!props.campaign.strategies.includes(tier.strategy)) {
      error.value = prefix + '请选择本场开放的优惠方式。'
      return
    }
    const isRatio = isDiscountRate(tier.strategy)
    if (tier.strategy !== 'N' && !(isRatio ? ratio.test(tier.amount) && Number(tier.amount) > 0 && Number(tier.amount) <= 1 : isPrice(tier.amount))) {
      error.value = prefix + (isRatio ? '折扣比例须大于 0 且不超过 1，例如 0.85。' : '请填写有效的减免金额。')
      return
    }
    if (requiresThreshold(tier.strategy) && !isPrice(tier.threshold)) {
      error.value = prefix + '请填写有效的满额门槛。'
      return
    }
    const minimumRealPaidCount = props.campaign.virtualGroupEnabled && !skip.value && people > 2
      ? tier.minimumRealPaidCount : ''
    if (minimumRealPaidCount !== '' && (!Number.isSafeInteger(minimumRealPaidCount)
      || minimumRealPaidCount < 2 || minimumRealPaidCount >= people)) {
      error.value = prefix + '最低真实付款人数须至少为 2 人，且小于成团人数。'
      return
    }
    validated.push({
      minimumRealPaidCount: minimumRealPaidCount === '' ? null : minimumRealPaidCount,
      targetCount: people, memberPrice: tier.memberPrice,
      leaderPrice: skip.value ? undefined : tier.leaderPrice || undefined, strategy: tier.strategy,
      amount: tier.strategy === 'N' ? tier.memberPrice : tier.amount,
      threshold: requiresThreshold(tier.strategy) ? tier.threshold : undefined,
    })
  }
  emit('submit', {
    skuId: selected.value.skuId, playType: playType.value, validMinutes: Number(duration.value), tiers: validated,
    skipGroupPrice: skip.value ? validated[0]?.memberPrice : undefined, version: props.editing?.version,
  })
}

function addTier() {
  if (tiers.value.length < maxTiers.value) tiers.value.push(newTier(tiers.value.length))
}
</script>

<template>
  <form class="workflow-form enrollment-form" @submit.prevent="save">
    <fieldset class="campaign-fields" :disabled="busy">
      <legend>报名商品</legend>
      <div v-if="editing" class="enrollment-selected">
        <strong>{{ editing.goodsName || editing.skuId }}</strong>
        <span class="technical-id">{{ editing.skuId }}</span>
        <span v-if="source?.originalPrice != null">提交时原价 {{ money(source.originalPrice) }}</span>
      </div>
      <ShopDailySkuPicker v-else :token="token" :selected="selected" :saved-quote="false" :disabled="busy"
        :search-skus="search" @select="selected = $event" @session-failure="emit('sessionFailure', $event)" />
    </fieldset>
    <fieldset class="campaign-fields" :disabled="busy">
      <legend>报名方案</legend>
      <div class="workflow-form-grid">
        <label class="field-label">拼团玩法
          <select v-model="playType" class="field-input">
            <option v-for="play in campaign.plays" :key="play" :value="play">{{ dailyPlayLabels[play] }}</option>
          </select>
        </label>
        <label class="field-label">单团有效期（分钟）
          <input v-model.number="duration" class="field-input" type="number" :min="campaign.minMinutes"
            :max="campaign.maxMinutes" required>
        </label>
      </div>
    </fieldset>
    <fieldset v-for="(tier, index) in tiers" :key="tier.key" class="campaign-fields" :disabled="busy">
      <legend>{{ ladder ? `第 ${index + 1} 档` : '拼团价格' }}</legend>
      <div class="workflow-form-grid">
        <label v-if="!skip" class="field-label">成团人数
          <input v-model.number="tier.targetCount" class="field-input" type="number" :min="minPeople" :max="maxPeople" required>
        </label>
        <label v-if="campaign.virtualGroupEnabled && !skip && Number(tier.targetCount) > 2" class="field-label">
          最低真实付款人数（留空关闭虚拟成团）
          <input v-model.number="tier.minimumRealPaidCount" class="field-input" type="number"
            min="2" :max="Number(tier.targetCount) - 1" step="1">
        </label>
        <label class="field-label">优惠方式
          <select v-model="tier.strategy" class="field-input">
            <option v-for="strategy in campaign.strategies" :key="strategy" :value="strategy">{{ STRATEGY_LABELS[strategy] }}</option>
          </select>
        </label>
        <label v-if="requiresThreshold(tier.strategy)" class="field-label">满额门槛（元）
          <input v-model.trim="tier.threshold" class="field-input" inputmode="decimal" maxlength="9" required>
        </label>
        <label v-if="tier.strategy !== 'N'" class="field-label">
          {{ isDiscountRate(tier.strategy) ? '折扣比例（如 0.85）' : '减免金额（元）' }}
          <input v-model.trim="tier.amount" class="field-input" inputmode="decimal" maxlength="9" required>
        </label>
        <label class="field-label">{{ skip ? '最终免拼价（元）' : '最终团员价（元）' }}
          <input v-model.trim="tier.memberPrice" class="field-input" inputmode="decimal" maxlength="9" required>
        </label>
        <label v-if="!skip" class="field-label">最终团长价（元，可选）
          <input v-model.trim="tier.leaderPrice" class="field-input" inputmode="decimal" maxlength="9" placeholder="沿用团员价">
        </label>
      </div>
      <div v-if="tier.strategy !== 'N' || (ladder && tiers.length > 2)" class="workflow-actions enrollment-tier-actions">
        <Button v-if="tier.strategy !== 'N'" variant="secondary" :disabled="busy || !selected || selected.originalPrice === ''" @click="applyPreview(tier)">试算团员价</Button>
        <Button v-if="ladder && tiers.length > 2" variant="ghost" :aria-label="`移除第 ${index + 1} 档`" @click="tiers.splice(index, 1)">移除</Button>
      </div>
    </fieldset>
    <Button v-if="ladder && tiers.length < maxTiers" class="enrollment-add-tier" variant="secondary" :disabled="busy" @click="addTier">添加档位</Button>
    <p v-if="error || issue" class="form-error" role="alert">{{ issue || error }}</p>
    <div class="workflow-actions">
      <Button type="submit" :disabled="busy">
        {{ busy ? '正在提交' : hasCurrentApproval(editing) ? '提交复审' : '提交报名' }}
      </Button>
      <Button variant="secondary" :disabled="busy" @click="emit('cancel')">取消</Button>
    </div>
  </form>
</template>

<style scoped>
.enrollment-form { margin-top: 1rem; }
.enrollment-form .workflow-form-grid { margin-bottom: .5rem; }
.enrollment-selected { display: flex; flex-wrap: wrap; align-items: baseline; gap: .25rem 1rem; overflow-wrap: anywhere; }
.enrollment-selected span { color: var(--muted-foreground); }
.enrollment-tier-actions { margin-top: .5rem; }
.enrollment-add-tier { justify-self: start; }
</style>
