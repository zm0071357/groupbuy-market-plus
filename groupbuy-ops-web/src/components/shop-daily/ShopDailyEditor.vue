<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, shallowRef } from 'vue'
import { Plus, Trash2 } from 'lucide-vue-next'
import { activityCustomerRuleDefaults, activityCustomerRuleError, readActivityCustomerRule } from '../../api/activity-customer-rule'
import { activityAudienceMatchMode, activityAudienceTagIds, audienceTagsApi, type LoadAudienceTags } from '../../api/audience-tags'
import AudienceTagSelect from '../AudienceTagSelect.vue'
import { dailyPlayLabels, shopDailyApi, type DailyActivity, type DailyActivityInput, type DailyPlay,
  type DailyTier, type ShopDailyActivityPolicy, type ShopSku } from '../../api/shop-daily'
import Button from '../ui/Button.vue'
import ActivityCustomerRuleFields from '../ActivityCustomerRuleFields.vue'
import ShopDailyPriceHelper from './ShopDailyPriceHelper.vue'
import ShopDailySkuPicker from './ShopDailySkuPicker.vue'
import { dailyFailure, fromBeijingInput, isPrice, isWorkspaceSessionFailure, maxTiers, toBeijingInput } from './daily-activity-fields'

const props = defineProps<{
  activity?: DailyActivity
  token: string
  saving: boolean
}>()
const emit = defineEmits<{
  save: [input: DailyActivityInput]
  cancel: []
  sessionFailure: [failure: unknown]
}>()

interface TierInput {
  readonly key: number
  target: number | ''
  member: string
  leader: string
  minimumRealPaidCount: number | ''
}

let tierKey = 0
function tierInput(tier?: DailyTier, target: number | '' = 2): TierInput {
  return { key: ++tierKey, target: tier?.targetCount ?? target, member: String(tier?.memberPrice ?? ''),
    leader: String(tier?.leaderPrice ?? ''), minimumRealPaidCount: tier?.minimumRealPaidCount ?? '' }
}

const initial = props.activity
const selected = shallowRef<ShopSku | null>(initial ? {
  skuId: initial.skuId, name: initial.goodsName, originalPrice: initial.originalPrice, status: 'SELLABLE',
} : null)
const savedQuote = ref(Boolean(initial))
const draft = reactive({
  name: initial?.name ?? '',
  playType: initial?.playType ?? 'ORDINARY' as DailyPlay,
  start: initial ? toBeijingInput(initial.startTime) : '',
  end: initial ? toBeijingInput(initial.endTime) : '',
  validMinutes: (initial?.validMinutes ?? 60) as number | '',
  userLimit: (initial?.userLimit ?? 1) as number | '',
  tiers: initial?.tiers.map(tier => tierInput(tier)) ?? [tierInput()],
})
const error = ref('')
const audienceTagIds = ref(activityAudienceTagIds(initial))
const audienceMatchMode = ref(activityAudienceMatchMode(initial))
const loadAudienceTags: LoadAudienceTags = (keyword, cursor, signal) =>
  audienceTagsApi.forShop(props.token, keyword, cursor, signal)

function audienceError(failure: unknown) {
  if (isWorkspaceSessionFailure(failure)) emit('sessionFailure', failure)
  return dailyFailure(failure, '加载商城人群标签失败，请重试。')
}

const customerNewDays = ref<number | ''>(initial?.customerNewDays ?? activityCustomerRuleDefaults.customerNewDays)
const customerMaxCompletedOrders = ref<number | ''>(initial?.customerMaxCompletedOrders ?? activityCustomerRuleDefaults.customerMaxCompletedOrders)
const policyError = ref('')
const loadingPolicy = ref(true)
const policy = shallowRef<ShopDailyActivityPolicy>()
const allowedPlays = computed(() => (Object.keys(dailyPlayLabels) as DailyPlay[]).filter(play => policy.value?.allowedPlayTypes.includes(play)))
const playAllowed = computed(() => allowedPlays.value.includes(draft.playType))
let policyRequest: AbortController | undefined
const ladder = computed(() => draft.playType === 'LADDER')
const skip = computed(() => draft.playType === 'SKIP_GROUP')
const oldBringsNew = computed(() => draft.playType === 'OLD_BRINGS_NEW')

async function loadPolicy(interactive = false) {
  policyRequest?.abort()
  const current = new AbortController()
  policyRequest = current
  loadingPolicy.value = true
  policyError.value = ''
  try {
    const result = await shopDailyApi.activityPolicy({ token: props.token, signal: current.signal, interactive })
    if (current.signal.aborted) return
    policy.value = result
    const defaultPlay = allowedPlays.value[0]
    if (!initial && !playAllowed.value && defaultPlay) {
      draft.playType = defaultPlay
      changePlay()
    }
  } catch (failure) {
    if (current.signal.aborted) return
    if (isWorkspaceSessionFailure(failure)) emit('sessionFailure', failure)
    else policyError.value = dailyFailure(failure, '加载商城活动规则失败，请重试。')
  } finally {
    if (policyRequest === current) loadingPolicy.value = false
  }
}

function changePlay() {
  error.value = ''
  const first = draft.tiers[0]
  if (skip.value) {
    draft.tiers = [tierInput()]
    draft.tiers[0].target = 1
    draft.tiers[0].member = first?.member ?? ''
    return
  }
  if (!first) {
    draft.tiers = [tierInput()]
  } else if (first.target === 1) {
    first.target = 2
  }
  if (!ladder.value) draft.tiers = draft.tiers.slice(0, 1)
  if (ladder.value && draft.tiers.length < 2) addTier()
}

function addTier() {
  const last = draft.tiers.at(-1)?.target
  const next = typeof last === 'number' && last < 100 ? last + 1 : ''
  draft.tiers.push(tierInput(undefined, next))
}

function selectSku(sku: ShopSku) {
  selected.value = sku
  savedQuote.value = false
  error.value = ''
}

function validInteger(value: number | '', min: number, max: number): value is number {
  return typeof value === 'number' && Number.isInteger(value) && value >= min && value <= max
}

function submit() {
  error.value = ''
  if (loadingPolicy.value || !playAllowed.value) return
  const customerRule = oldBringsNew.value ? readActivityCustomerRule(customerNewDays.value, customerMaxCompletedOrders.value) : null
  if (oldBringsNew.value && !customerRule) {
    error.value = activityCustomerRuleError
    return
  }
  const sku = selected.value
  const name = draft.name.trim()
  const startTime = fromBeijingInput(draft.start)
  const endTime = fromBeijingInput(draft.end)
  if (!sku) {
    error.value = '请先选择一个可售 SKU。'
    return
  }
  if (!name || name.length > 100) {
    error.value = '请输入活动名称，最多 100 个字符。'
    return
  }
  if (!startTime || !endTime || Date.parse(startTime) <= Date.now() || endTime <= startTime) {
    error.value = '开场时间须晚于当前时间，结束时间须晚于开场时间。'
    return
  }
  if (!validInteger(draft.validMinutes, 1, 1440) || !validInteger(draft.userLimit, 1, 100)) {
    error.value = '单团有效期为 1 至 1440 分钟，每人限购为 1 至 100 件。'
    return
  }
  const tiers: DailyTier[] = []
  for (const [index, tier] of draft.tiers.entries()) {
    const targetCount = skip.value ? 1 : tier.target
    if (!validInteger(targetCount, skip.value ? 1 : 2, 100) || !isPrice(tier.member)) {
      error.value = '请填写有效的成团人数和最终团员价。价格须为正数，最多两位小数。'
      return
    }
    if (!skip.value && tier.leader && (!isPrice(tier.leader) || Number(tier.leader) > Number(tier.member))) {
      error.value = '团长价须为正数，且不高于同档团员价。'
      return
    }
    const previous = tiers[index - 1]
    if (previous && (targetCount <= previous.targetCount || Number(tier.member) >= Number(previous.memberPrice))) {
      error.value = '阶梯团的成团人数须逐档增加，团员价须逐档降低。'
      return
    }
    const minimumRealPaidCount = draft.playType === 'ORDINARY' && targetCount > 2 ? tier.minimumRealPaidCount : ''
    if (minimumRealPaidCount !== '' && !validInteger(minimumRealPaidCount, 2, targetCount - 1)) {
      error.value = '最低真实付款人数须至少为 2 人，且小于成团人数。'
      return
    }
    tiers.push({ targetCount, memberPrice: tier.member,
      minimumRealPaidCount: minimumRealPaidCount === '' ? null : minimumRealPaidCount,
      ...(!skip.value && tier.leader ? { leaderPrice: tier.leader } : {}) })
  }
  emit('save', {
    name, skuId: sku.skuId, playType: draft.playType, startTime, endTime,
    validMinutes: draft.validMinutes, userLimit: draft.userLimit, tiers,
    ...customerRule,
    requiredAudienceTagIds: audienceTagIds.value,
    audienceTagMatchMode: audienceTagIds.value.length ? audienceMatchMode.value : 'ANY',
    ...(initial ? { version: initial.version } : {}),
  })
}

onMounted(() => void loadPolicy())
onUnmounted(() => policyRequest?.abort())
</script>

<template>
  <form class="daily-editor" :aria-busy="saving || loadingPolicy" @submit.prevent="submit" @input="error = ''">
    <fieldset class="daily-editor-fields" :disabled="saving">
      <section class="daily-editor-section" aria-labelledby="daily-sku-heading">
        <h3 id="daily-sku-heading">活动商品</h3>
        <ShopDailySkuPicker :token="token" :selected="selected" :saved-quote="savedQuote" :disabled="saving" @select="selectSku" @session-failure="emit('sessionFailure', $event)" />
      </section>

      <section class="daily-editor-section" aria-labelledby="daily-schedule-heading">
        <h3 id="daily-schedule-heading">活动与排期</h3>
        <p v-if="loadingPolicy" class="daily-editor-note" role="status">正在加载商城活动规则…</p>
        <div v-else-if="policyError" class="daily-policy-error">
          <p class="form-error" role="alert">{{ policyError }}</p>
          <Button variant="secondary" @click="loadPolicy(true)">重试</Button>
        </div>
        <p v-else-if="!allowedPlays.length" class="daily-editor-note">商城当前未开放可用的拼团玩法。</p>
        <p v-else-if="!playAllowed" class="daily-editor-note">原玩法已停用，请选择当前开放的玩法。</p>
        <div class="daily-form-grid">
          <label class="field-label">
            活动名称
            <input v-model.trim="draft.name" class="field-input" required maxlength="100" autocomplete="off" />
          </label>
          <label class="field-label">
            拼团玩法
            <select v-model="draft.playType" class="field-input" :disabled="loadingPolicy || !allowedPlays.length" @change="changePlay">
              <option v-if="!playAllowed" :value="draft.playType" disabled>
                {{ initial ? dailyPlayLabels[draft.playType] : '请选择拼团玩法' }}
              </option>
              <option v-for="play in allowedPlays" :key="play" :value="play">{{ dailyPlayLabels[play] }}</option>
            </select>
          </label>
          <label class="field-label">
            开场时间（北京时间）
            <input v-model="draft.start" class="field-input" type="datetime-local" required />
          </label>
          <label class="field-label">
            结束时间（北京时间）
            <input v-model="draft.end" class="field-input" type="datetime-local" required />
          </label>
          <label class="field-label">
            单团有效期（分钟）
            <input v-model.number="draft.validMinutes" class="field-input" type="number" required min="1" max="1440" step="1" />
          </label>
          <label class="field-label">
            每人限购（件）
            <input v-model.number="draft.userLimit" class="field-input" type="number" required min="1" max="100" step="1" />
          </label>
        </div>
      </section>

      <section class="daily-editor-section" aria-labelledby="daily-audience-heading">
        <h3 id="daily-audience-heading">参与人群</h3>
        <AudienceTagSelect v-model="audienceTagIds" v-model:match-mode="audienceMatchMode"
          :initial-tag="initial?.requiredAudienceTagName && initial.requiredAudienceTagId
            ? { id: initial.requiredAudienceTagId, name: initial.requiredAudienceTagName } : null"
          :load-tags="loadAudienceTags" :describe-failure="audienceError" :disabled="saving" />
      </section>

      <section v-if="oldBringsNew" class="daily-editor-section" aria-labelledby="daily-customer-rule-heading">
        <h3 id="daily-customer-rule-heading">老带新门槛</h3>
        <ActivityCustomerRuleFields v-model:new-days="customerNewDays" v-model:max-completed-orders="customerMaxCompletedOrders" />
      </section>

      <section class="daily-editor-section" aria-labelledby="daily-price-heading">
        <div class="daily-section-heading">
          <h3 id="daily-price-heading">{{ ladder ? '阶梯档位与价格' : '拼团价格' }}</h3>
          <Button v-if="ladder" variant="secondary" :disabled="draft.tiers.length >= maxTiers" @click="addTier">
            <Plus :size="16" aria-hidden="true" /> 添加档位
          </Button>
        </div>
        <p class="daily-editor-note" v-if="ladder">同一 SKU，成团人数逐档增加，团员价逐档降低。</p>
        <p class="daily-editor-note" v-else-if="skip">免拼活动由消费者直接参与，按最终拼团价锁单。</p>
        <p v-if="policy && !policy.allowedDiscountStrategies.length" class="daily-editor-note">
          商城当前未开放辅助优惠试算，可以直接填写最终价格。
        </p>

        <fieldset v-for="(tier, index) in draft.tiers" :key="tier.key" class="daily-tier">
          <legend v-if="ladder">第 {{ index + 1 }} 档</legend>
          <div class="daily-form-grid daily-tier-grid">
            <label v-if="!skip" class="field-label">
              成团人数
              <input v-model.number="tier.target" :aria-label="ladder ? '第 ' + (index + 1) + ' 档成团人数' : undefined" class="field-input" type="number" required min="2" max="100" step="1" />
            </label>
            <label v-if="draft.playType === 'ORDINARY' && Number(tier.target) > 2" class="field-label">
              最低真实付款人数（留空关闭虚拟成团）
              <input v-model.number="tier.minimumRealPaidCount" class="field-input" type="number"
                min="2" :max="Number(tier.target) - 1" step="1" />
            </label>
            <label class="field-label">
              {{ skip ? '最终拼团价（元）' : '最终团员价（元）' }}
              <input v-model.trim="tier.member" class="field-input" inputmode="decimal" maxlength="9" required />
            </label>
            <label v-if="!skip" class="field-label">
              最终团长价（元，可选）
              <input v-model.trim="tier.leader" class="field-input" inputmode="decimal" maxlength="9" placeholder="沿用团员价" />
            </label>
          </div>
          <div class="daily-price-tools">
            <template v-if="policy?.allowedDiscountStrategies.length">
              <ShopDailyPriceHelper :base="selected?.originalPrice ?? null" :saved-quote="savedQuote"
                :strategies="policy.allowedDiscountStrategies" audience="团员" :disabled="saving" @apply="tier.member = $event" />
              <ShopDailyPriceHelper v-if="!skip" :base="isPrice(tier.member) ? tier.member : null"
                :strategies="policy.allowedDiscountStrategies" audience="团长" :disabled="saving" @apply="tier.leader = $event" />
            </template>
            <Button
              v-if="ladder && draft.tiers.length > 2" variant="ghost" :aria-label="'移除第 ' + (index + 1) + ' 档'"
              @click="draft.tiers.splice(index, 1)"
            ><Trash2 :size="16" aria-hidden="true" /> 移除档位</Button>
          </div>
        </fieldset>
      </section>
    </fieldset>

    <footer class="daily-editor-actions">
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
      <Button variant="secondary" :disabled="saving" @click="emit('cancel')">取消</Button>
      <Button type="submit" :disabled="saving || loadingPolicy || !playAllowed">{{ saving ? '正在保存…' : activity?.status === 'SCHEDULED' ? '保存排期修改' : activity && activity.status !== 'DRAFT' ? '保存配置' : '保存草稿' }}</Button>
    </footer>
  </form>
</template>

<style scoped>
.daily-editor, .daily-editor-fields, .daily-editor-section { display: grid; min-width: 0; }
.daily-editor-fields, .daily-tier { border: 0; margin: 0; padding: 0; min-inline-size: 0; }
.daily-editor-section { gap: .75rem; padding: 1.125rem; }
.daily-editor-section + .daily-editor-section, .daily-editor-actions { border-top: 1px solid var(--rule); }
.daily-editor-section h3 { font-size: 1rem; margin: 0; font-weight: 650; }
.daily-section-heading, .daily-price-tools, .daily-editor-actions { display: flex; flex-wrap: wrap; gap: .625rem 1rem; align-items: center; }
.daily-section-heading { justify-content: space-between; }
.daily-form-grid { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: .75rem 1rem; }
.daily-tier-grid { grid-template-columns: repeat(3,minmax(0,1fr)); }
.daily-tier legend { font-size: .875rem; color: var(--muted-foreground); padding: .25rem 0; }
.daily-tier + .daily-tier { border-top: 1px solid var(--rule); padding-top: .5rem; }
.daily-tier .field-label, .daily-tier .field-input, .daily-form-grid .field-input { min-width: 0; }
.daily-price-tools { margin-top: .375rem; align-items: start; }
.daily-editor-note { margin: 0; color: var(--muted-foreground); }
.daily-policy-error { display: flex; align-items: center; flex-wrap: wrap; gap: .5rem; }
.daily-policy-error p { margin: 0; }
.daily-editor-actions { padding: .875rem 1.125rem; justify-content: end; }
.daily-editor-actions .form-error { flex: 1 1 100%; margin: 0; }
@media (max-width: 650px) {
  .daily-form-grid, .daily-tier-grid { grid-template-columns: 1fr; }
  .daily-editor-actions { justify-content: stretch; }
  .daily-editor-actions .button { flex: 1 1 0; }
}
</style>
