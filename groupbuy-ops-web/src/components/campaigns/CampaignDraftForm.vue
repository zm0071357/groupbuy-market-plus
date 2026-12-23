<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { activityCustomerRuleDefaults, activityCustomerRuleError, readActivityCustomerRule } from '../../api/activity-customer-rule'
import { PLAY_LABELS, STRATEGY_LABELS, type Campaign, type CampaignDraft, type CampaignOptions,
  type CampaignSaveInput, type Play, type Strategy } from '../../api/campaign'
import { activityAudienceMatchMode, activityAudienceSummary, activityAudienceTagIds, type LoadAudienceTags } from '../../api/audience-tags'
import { errorMessage } from '../../api/merchant'
import AudienceTagSelect from '../AudienceTagSelect.vue'
import ActivityCustomerRuleFields from '../ActivityCustomerRuleFields.vue'
import Button from '../ui/Button.vue'
import { instantShanghai, localShanghai } from './campaignDisplay'

const props = defineProps<{ campaign: Campaign | null; options: CampaignOptions | null; busy: boolean; issue: string; loadAudienceTags: LoadAudienceTags }>()
const emit = defineEmits<{ submit: [draft: CampaignSaveInput]; cancel: [] }>()
const locked = computed(() => props.campaign !== null && props.campaign.status !== 'DRAFT')
const draft = reactive<CampaignDraft>({
  name: props.campaign?.name ?? '',
  virtualGroupEnabled: props.campaign?.virtualGroupEnabled ?? false,
  description: props.campaign?.description ?? '',
  enrollStart: localShanghai(props.campaign?.enrollStart ?? ''),
  enrollEnd: localShanghai(props.campaign?.enrollEnd ?? ''),
  startAt: localShanghai(props.campaign?.startAt ?? ''),
  endAt: localShanghai(props.campaign?.endAt ?? ''),
  plays: initialChoices<Play>(props.campaign?.plays, props.options?.plays, 'ORDINARY'),
  strategies: initialChoices<Strategy>(props.campaign?.strategies, props.options?.strategies, 'N'),
  minPeople: props.campaign?.minPeople ?? 2,
  maxPeople: props.campaign?.maxPeople ?? 10,
  minMinutes: props.campaign?.minMinutes ?? 15,
  maxMinutes: props.campaign?.maxMinutes ?? 1440,
})
const failure = ref('')
const audienceTagIds = ref(activityAudienceTagIds(props.campaign))
const audienceMatchMode = ref(activityAudienceMatchMode(props.campaign))
const audienceError = (failure: unknown) => errorMessage(failure, '加载商城人群标签失败，请重试。')
const customerNewDays = ref<number | ''>(props.campaign?.customerNewDays ?? activityCustomerRuleDefaults.customerNewDays)
const customerMaxCompletedOrders = ref<number | ''>(props.campaign?.customerMaxCompletedOrders ?? activityCustomerRuleDefaults.customerMaxCompletedOrders)
const oldBringsNew = computed(() => draft.plays.includes('OLD_BRINGS_NEW'))
const removedChoices = !locked.value && props.campaign !== null
  && (draft.plays.length < props.campaign.plays.length || draft.strategies.length < props.campaign.strategies.length)

function initialChoices<T>(saved: T[] | undefined, available: T[] | undefined, fallback: T) {
  if (locked.value) return [...(saved ?? [])]
  return (saved ?? [fallback]).filter(item => available?.includes(item))
}

function save() {
  if (props.busy) return
  failure.value = ''
  const name = draft.name.trim()
  const description = draft.description.trim()
  if (!name) {
    failure.value = '请填写活动名称。'
    return
  }
  if (locked.value) {
    emit('submit', { name, description })
    return
  }
  const customerRule = oldBringsNew.value ? readActivityCustomerRule(customerNewDays.value, customerMaxCompletedOrders.value) : null
  if (oldBringsNew.value && !customerRule) {
    failure.value = activityCustomerRuleError
    return
  }
  const result: CampaignDraft = {
    ...draft,
    name,
    description,
    enrollStart: instantShanghai(draft.enrollStart),
    enrollEnd: instantShanghai(draft.enrollEnd),
    startAt: instantShanghai(draft.startAt),
    endAt: instantShanghai(draft.endAt),
    ...customerRule,
    requiredAudienceTagIds: audienceTagIds.value,
    audienceTagMatchMode: audienceTagIds.value.length ? audienceMatchMode.value : 'ANY',
  }
  if (result.plays.length === 0 || result.strategies.length === 0) {
    failure.value = '请选择至少一种拼团方式和优惠。'
    return
  }
  const enrollStart = Date.parse(result.enrollStart)
  const enrollEnd = Date.parse(result.enrollEnd)
  const start = Date.parse(result.startAt)
  const end = Date.parse(result.endAt)
  if (!(enrollStart < enrollEnd && enrollEnd <= start && start < end)) {
    failure.value = '请按报名开始、报名截止、活动开场、活动结束的顺序填写。'
    return
  }
  if (result.minPeople > result.maxPeople || result.minMinutes > result.maxMinutes) {
    failure.value = '人数或时长的最小值不能超过最大值。'
    return
  }
  if (result.plays.includes('SKIP_GROUP') && result.minPeople > 1) {
    failure.value = '开放免拼时，最小成团人数应为 1 人。'
    return
  }
  if (result.plays.includes('TIERED') && result.maxPeople <= Math.max(result.minPeople, 2)) {
    failure.value = '开放阶梯团时，人数范围内应至少有两个可选档位。'
    return
  }
  emit('submit', result)
}
</script>

<template>
  <form class="workflow-form" @submit.prevent="save">
    <label class="field-label">活动名称
      <input v-model="draft.name" class="field-input" required maxlength="100" :disabled="busy">
    </label>
    <label class="field-label">活动说明
      <textarea v-model="draft.description" class="field-input" rows="3" maxlength="1000" :disabled="busy" />
    </label>
    <template v-if="!locked">
      <fieldset class="campaign-fields" :disabled="busy">
        <legend>活动排期（北京时间）</legend>
        <div class="workflow-form-grid">
          <label class="field-label">开始报名<input v-model="draft.enrollStart" type="datetime-local" class="field-input" required></label>
          <label class="field-label">报名截止<input v-model="draft.enrollEnd" type="datetime-local" class="field-input" required></label>
          <label class="field-label">活动开场<input v-model="draft.startAt" type="datetime-local" class="field-input" required></label>
          <label class="field-label">活动结束<input v-model="draft.endAt" type="datetime-local" class="field-input" required></label>
        </div>
      </fieldset>
      <p v-if="removedChoices">商城已关闭草稿中的部分玩法或优惠方式，保存时会移除这些选项。</p>
      <fieldset class="campaign-fields" :disabled="busy">
        <legend>开放玩法</legend>
        <div class="campaign-choice-row">
          <p v-if="!options?.plays.length">商城当前没有开放拼团玩法。</p>
          <label v-for="play in options?.plays" :key="play">
            <input v-model="draft.plays" type="checkbox" :value="play"> {{ PLAY_LABELS[play] }}
          </label>
        </div>
      </fieldset>
    </template>
    <fieldset v-if="!locked" class="campaign-fields" :disabled="busy">
      <legend>成团设置</legend>
      <div class="campaign-choice-row">
        <label>
          <input v-model="draft.virtualGroupEnabled" type="checkbox"> 允许店铺启用虚拟成团
        </label>
      </div>
    </fieldset>
    <fieldset v-if="!locked" class="campaign-fields" :disabled="busy">
      <legend>参与人群</legend>
      <AudienceTagSelect v-model="audienceTagIds" v-model:match-mode="audienceMatchMode"
        :initial-tag="campaign?.requiredAudienceTagName && campaign.requiredAudienceTagId
          ? { id: campaign.requiredAudienceTagId, name: campaign.requiredAudienceTagName } : null"
        :load-tags="loadAudienceTags" :describe-failure="audienceError" :disabled="busy" />
    </fieldset>
    <p v-else>参与人群 {{ activityAudienceSummary(campaign) }}</p>
    <fieldset v-if="oldBringsNew" class="campaign-fields" :disabled="busy || locked">
      <legend>老带新门槛</legend>
      <ActivityCustomerRuleFields v-model:new-days="customerNewDays" v-model:max-completed-orders="customerMaxCompletedOrders" />
    </fieldset>
    <template v-if="!locked">
      <fieldset class="campaign-fields" :disabled="busy">
        <legend>可选优惠</legend>
        <div class="campaign-choice-row">
          <p v-if="!options?.strategies.length">商城当前没有开放优惠方式。</p>
          <label v-for="strategy in options?.strategies" :key="strategy">
            <input v-model="draft.strategies" type="checkbox" :value="strategy"> {{ STRATEGY_LABELS[strategy] }}
          </label>
        </div>
      </fieldset>
      <fieldset class="campaign-fields" :disabled="busy">
        <legend>报名参数范围</legend>
        <div class="workflow-form-grid">
          <label class="field-label">最小成团人数（人）<input v-model.number="draft.minPeople" type="number" class="field-input" min="1" max="100" required></label>
          <label class="field-label">最大成团人数（人）<input v-model.number="draft.maxPeople" type="number" class="field-input" min="1" max="100" required></label>
          <label class="field-label">最短单团有效期（分钟）<input v-model.number="draft.minMinutes" type="number" class="field-input" min="1" max="43200" required></label>
          <label class="field-label">最长单团有效期（分钟）<input v-model.number="draft.maxMinutes" type="number" class="field-input" min="1" max="43200" required></label>
        </div>
      </fieldset>
    </template>
    <p v-if="failure || issue" class="form-error" role="alert">{{ failure || issue }}</p>
    <div class="workflow-actions campaign-form-footer">
      <Button type="submit" :disabled="busy">{{ busy ? '正在保存' : locked ? '保存展示内容' : '保存草稿' }}</Button>
      <Button variant="secondary" :disabled="busy" @click="emit('cancel')">取消</Button>
    </div>
  </form>
</template>
