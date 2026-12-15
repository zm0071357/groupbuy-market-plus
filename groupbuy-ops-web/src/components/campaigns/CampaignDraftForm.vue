<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { PLAY_LABELS, STRATEGY_LABELS, type Campaign, type CampaignDraft, type Play, type Strategy } from '../../api/campaign'
import Button from '../ui/Button.vue'
import { instantShanghai, localShanghai } from './campaignDisplay'

const props = defineProps<{ campaign: Campaign | null; busy: boolean; issue: string }>()
const emit = defineEmits<{ submit: [draft: CampaignDraft]; cancel: [] }>()
const locked = computed(() => props.campaign !== null && props.campaign.status !== 'DRAFT')
const draft = reactive<CampaignDraft>({
  name: props.campaign?.name ?? '',
  description: props.campaign?.description ?? '',
  enrollStart: localShanghai(props.campaign?.enrollStart ?? ''),
  enrollEnd: localShanghai(props.campaign?.enrollEnd ?? ''),
  startAt: localShanghai(props.campaign?.startAt ?? ''),
  endAt: localShanghai(props.campaign?.endAt ?? ''),
  plays: [...(props.campaign?.plays ?? ['ORDINARY'])],
  strategies: [...(props.campaign?.strategies ?? ['N'])],
  minPeople: props.campaign?.minPeople ?? 2,
  maxPeople: props.campaign?.maxPeople ?? 10,
  minMinutes: props.campaign?.minMinutes ?? 15,
  maxMinutes: props.campaign?.maxMinutes ?? 1440,
})
const failure = ref('')

function save() {
  if (props.busy) return
  failure.value = ''
  const result: CampaignDraft = {
    ...draft,
    name: draft.name.trim(),
    description: draft.description.trim(),
    enrollStart: locked.value ? props.campaign!.enrollStart : instantShanghai(draft.enrollStart),
    enrollEnd: locked.value ? props.campaign!.enrollEnd : instantShanghai(draft.enrollEnd),
    startAt: locked.value ? props.campaign!.startAt : instantShanghai(draft.startAt),
    endAt: locked.value ? props.campaign!.endAt : instantShanghai(draft.endAt),
  }
  if (!result.name) {
    failure.value = '请填写活动名称。'
    return
  }
  if (!locked.value) {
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
      <fieldset class="campaign-fields" :disabled="busy">
        <legend>开放玩法</legend>
        <div class="campaign-choice-row">
          <label v-for="(label, key) in PLAY_LABELS" :key="key">
            <input v-model="draft.plays" type="checkbox" :value="key as Play"> {{ label }}
          </label>
        </div>
      </fieldset>
      <fieldset class="campaign-fields" :disabled="busy">
        <legend>可选优惠</legend>
        <div class="campaign-choice-row">
          <label v-for="(label, key) in STRATEGY_LABELS" :key="key">
            <input v-model="draft.strategies" type="checkbox" :value="key as Strategy"> {{ label }}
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
