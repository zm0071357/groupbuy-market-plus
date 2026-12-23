<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  campaignApi, PLAY_LABELS, STRATEGY_LABELS, type Campaign,
  type CampaignTier, type CampaignProduct, type Play, type Submission, type SubmissionDraft,
} from '../../api/campaign'
import Button from '../ui/Button.vue'
import { formatPrice } from '../workflows/workflowDisplay'
import { isDiscountRate, requiresThreshold } from './campaignDisplay'
import { useCampaignList } from './useCampaignList'

const props = defineProps<{ shopId: string; campaign: Campaign; existing: Submission | null; busy: boolean; issue: string }>()
const emit = defineEmits<{ submit: [draft: SubmissionDraft]; cancel: [] }>()
const productList = useCampaignList((after, limit, signal) => campaignApi.listShopProducts(props.shopId, after, limit, signal))
const { rows: products, loading: productsLoading, error: productsError, cursors, hasNext: moreProducts } = productList
const selectedProduct = ref<CampaignProduct | null>(null)
const failure = ref('')
const initialPlay = props.existing?.play ?? props.campaign.plays[0]!
const draft = reactive<SubmissionDraft>({
  goodsId: props.existing?.goodsId ?? '',
  play: initialPlay,
  validMinutes: props.existing?.validMinutes ?? props.campaign.minMinutes,
  tiers: props.existing?.tiers.map(item => ({
    ...item, amount: isDiscountRate(item.strategy) ? Number((Number(item.amount) * 10).toFixed(3)) : item.amount,
  })) ?? [defaultTier(initialPlay)],
})
if (!props.existing && initialPlay === 'TIERED') addTier()

const tiered = computed(() => draft.play === 'TIERED')
const skipping = computed(() => draft.play === 'SKIP_GROUP')
const minPeople = computed(() => skipping.value ? 1 : Math.max(2, props.campaign.minPeople))

onMounted(() => { if (!props.existing) void productList.load() })

function defaultTier(play: Play, people?: number): CampaignTier {
  return {
    people: people ?? (play === 'SKIP_GROUP' ? 1 : Math.max(2, props.campaign.minPeople)),
    strategy: props.campaign.strategies[0]!,
    amount: '',
    threshold: null,
  }
}

function changePlay() {
  draft.tiers = [defaultTier(draft.play)]
  if (tiered.value) addTier()
}

function selectProduct() {
  selectedProduct.value = products.value.find(product => product.goodsId === draft.goodsId) ?? null
}

function addTier() {
  if (draft.tiers.length >= 10) return
  const last = draft.tiers.at(-1)
  const people = Math.min((last?.people ?? Math.max(2, props.campaign.minPeople)) + 1, props.campaign.maxPeople)
  draft.tiers.push(defaultTier(draft.play, people))
}

function changeStrategy(tier: CampaignTier) {
  tier.amount = ''
  tier.threshold = null
}

function save() {
  if (props.busy) return
  failure.value = ''
  if (!draft.goodsId) {
    failure.value = '请先选择本店商品。'
    return
  }
  const price = Number(selectedProduct.value?.originalPrice)
  const tiers = draft.tiers.map((tier) => {
    const amount = Number(tier.amount)
    const minimum = props.campaign.virtualGroupEnabled && !skipping.value && tier.people > 2
      ? tier.minimumRealPaidCount : null
    return {
      ...tier,
      minimumRealPaidCount: minimum == null || String(minimum) === '' ? null : Number(minimum),
      amount: isDiscountRate(tier.strategy) ? Number((amount / 10).toFixed(4)) : amount,
      threshold: requiresThreshold(tier.strategy) ? Number(tier.threshold) : null,
    }
  })
  for (const [index, tier] of tiers.entries()) {
    if (index > 0 && tier.people <= tiers[index - 1]!.people) {
      failure.value = `第 ${index + 1} 档的成团人数应高于上一档。`
      return
    }
    if (tier.minimumRealPaidCount !== null && (!Number.isSafeInteger(tier.minimumRealPaidCount)
      || tier.minimumRealPaidCount < 2 || tier.minimumRealPaidCount >= tier.people)) {
      failure.value = `第 ${index + 1} 档的最低真实付款人数须至少为 2 人，且小于成团人数。`
      return
    }
    if (selectedProduct.value !== null && tier.threshold !== null && price < tier.threshold) {
      failure.value = `第 ${index + 1} 档的优惠门槛高于商品单件原价。`
      return
    }
  }
  emit('submit', { ...draft, tiers })
}

</script>

<template>
  <form class="workflow-form" @submit.prevent="save">
    <template v-if="!existing">
      <label class="field-label">选择本店商品
        <select v-model="draft.goodsId" class="field-input" required :disabled="productsLoading || busy" @change="selectProduct">
          <option value="" disabled>{{ productsLoading ? '正在加载商品' : '请选择商品' }}</option>
          <option v-if="selectedProduct && !products.some(item => item.goodsId === draft.goodsId)" :value="draft.goodsId">{{ selectedProduct.name }}</option>
          <option v-for="item in products" :key="item.id" :value="item.goodsId">{{ item.name }} · {{ item.goodsId }}</option>
        </select>
      </label>
      <p v-if="selectedProduct" class="campaign-heading-context">
        {{ selectedProduct.name }} · 编号 {{ selectedProduct.goodsId }} · 单件原价 {{ formatPrice(selectedProduct.originalPrice) }}
      </p>
      <p v-if="productsError" class="form-error" role="alert">{{ productsError }}</p>
      <p v-else-if="!productsLoading && !products.length" class="field-hint">当前店铺没有可报名商品。</p>
      <div v-if="productsError || cursors.length > 1 || moreProducts" class="workflow-actions">
        <Button v-if="productsError" variant="secondary" :disabled="productsLoading || busy" @click="productList.load()">重新加载商品</Button>
        <Button v-if="cursors.length > 1" variant="secondary" :disabled="productsLoading || busy" @click="productList.previous">上一页商品</Button>
        <Button v-if="moreProducts" variant="secondary" :disabled="productsLoading || busy" @click="productList.next">下一页商品</Button>
      </div>
    </template>
    <p v-else class="campaign-subject">商品 <strong class="technical-id">{{ existing.goodsId }}</strong></p>
    <div class="workflow-form-grid">
      <label class="field-label">拼团方式
        <select v-model="draft.play" class="field-input" :disabled="busy" @change="changePlay">
          <option v-for="play in campaign.plays" :key="play" :value="play">{{ PLAY_LABELS[play] }}</option>
        </select>
      </label>
      <label class="field-label">单团有效期（分钟）
        <input v-model.number="draft.validMinutes" type="number" class="field-input"
          :min="campaign.minMinutes" :max="campaign.maxMinutes" required :disabled="busy">
      </label>
    </div>
    <fieldset v-for="(tier, index) in draft.tiers" :key="index" class="campaign-fields" :disabled="busy">
      <legend>{{ tiered ? `第 ${index + 1} 档` : '成团与优惠' }}</legend>
      <div class="workflow-form-grid">
        <label class="field-label">成团人数（人）
          <input v-model.number="tier.people" type="number" class="field-input" :min="minPeople"
            :max="skipping ? 1 : campaign.maxPeople" required :readonly="skipping">
        </label>
        <label v-if="campaign.virtualGroupEnabled && !skipping && tier.people > 2" class="field-label">
          最低真实付款人数（留空关闭虚拟成团）
          <input v-model.number="tier.minimumRealPaidCount" class="field-input" type="number" min="2"
            :max="tier.people - 1" step="1">
        </label>
        <label class="field-label">优惠策略
          <select v-model="tier.strategy" class="field-input" @change="changeStrategy(tier)">
            <option v-for="strategy in campaign.strategies" :key="strategy" :value="strategy">{{ STRATEGY_LABELS[strategy] }}</option>
          </select>
        </label>
        <label v-if="requiresThreshold(tier.strategy)" class="field-label">单件原价门槛（元）
          <input v-model="tier.threshold" type="number" class="field-input" min="0.01" step="0.01" required>
        </label>
        <label class="field-label">{{ isDiscountRate(tier.strategy) ? '折扣（如 8 表示 8 折）' : tier.strategy === 'N' ? '拼团价（元）' : '减免金额（元）' }}
          <input v-if="isDiscountRate(tier.strategy)" v-model="tier.amount" type="number" class="field-input"
            min="0.001" max="9.999" step="0.001" required>
          <input v-else v-model="tier.amount" type="number" class="field-input" min="0.01" step="0.01" required>
        </label>
      </div>
      <Button v-if="tiered && draft.tiers.length > 2" variant="secondary"
        class="campaign-form-footer" @click="draft.tiers.splice(index, 1)">移除这一档</Button>
    </fieldset>
    <div v-if="tiered && draft.tiers.length < 10">
      <Button variant="secondary" :disabled="busy" @click="addTier">添加档位</Button>
    </div>
    <p v-if="failure || issue" class="form-error" role="alert">{{ failure || issue }}</p>
    <div class="workflow-actions campaign-form-footer">
      <Button type="submit" :disabled="busy">{{ busy ? '正在提交' : '提交审核' }}</Button>
      <Button variant="secondary" :disabled="busy" @click="emit('cancel')">取消</Button>
    </div>
  </form>
</template>
