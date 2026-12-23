<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Strategy } from '../../api/campaign'
import type { Money } from '../../api/shop-daily'
import Button from '../ui/Button.vue'
import { estimatePrice, money, pricingOptions, pricingRuleByStrategy, type PricingRule } from './daily-activity-fields'

const props = defineProps<{
  base: Money | null
  audience: '团员' | '团长'
  disabled: boolean
  strategies: Strategy[]
  savedQuote?: boolean
}>()
const emit = defineEmits<{ apply: [price: string] }>()
const rules = computed(() => props.strategies.map(strategy => pricingRuleByStrategy[strategy]))
const rule = ref<PricingRule>()
const value = ref('')
const threshold = ref('')
const full = computed(() => rule.value === 'FULL_REDUCTION' || rule.value === 'FULL_DISCOUNT')
const ratio = computed(() => rule.value === 'DISCOUNT' || rule.value === 'FULL_DISCOUNT')
const result = computed(() => props.base === null || !rule.value
  ? null : estimatePrice(props.base, rule.value, value.value, threshold.value))

watch(rules, (available) => {
  if (!rule.value || !available.includes(rule.value)) {
    rule.value = available.includes('FIXED') ? 'FIXED' : available[0]
  }
}, { immediate: true })
</script>

<template>
  <details v-if="rules.length" class="price-helper">
    <summary>{{ audience }}优惠试算</summary>
    <div class="price-helper-body">
      <p v-if="base === null" class="price-helper-note">请先{{ audience === '团长' ? '填有效团员价' : '选择商品' }}。</p>
      <template v-else>
        <p class="price-helper-note">以{{ audience === '团长' ? '本档团员价' : savedQuote ? '保存时商城原价' : '商城原价' }} {{ money(base) }} 试算。</p>
        <div class="price-helper-fields">
          <label class="field-label">
            优惠方式
            <select v-model="rule" class="field-input" :disabled="disabled">
              <option v-for="key in rules" :key="key" :value="key">{{ pricingOptions[key] }}</option>
            </select>
          </label>
          <label v-if="full" class="field-label">
            满额门槛（元）
            <input v-model.trim="threshold" class="field-input" inputmode="decimal" maxlength="11" :disabled="disabled" />
          </label>
          <label class="field-label">
            {{ ratio ? '计算比例（%）' : rule === 'FIXED' ? '指定价（元）' : '减免额（元）' }}
            <input v-model.trim="value" class="field-input" inputmode="decimal" maxlength="11" :placeholder="ratio ? '如 90' : undefined" :disabled="disabled" />
          </label>
        </div>
        <div class="price-helper-result">
          <span v-if="result">试算 {{ money(result) }}</span>
          <Button variant="secondary" :disabled="!result || disabled" @click="result && emit('apply', result)">采用试算价</Button>
        </div>
      </template>
    </div>
  </details>
</template>

<style scoped>
.price-helper { min-width: 0; }
.price-helper[open] { flex: 1 1 min(100%, 28rem); }
.price-helper summary { cursor: pointer; width: fit-content; min-height: var(--control-height); align-content: center; color: var(--muted-foreground); }
.price-helper summary:hover { color: var(--primary); }
.price-helper-body { display: grid; gap: .5rem; border: 1px solid var(--border); border-radius: var(--radius); padding: .75rem; }
.price-helper-note { margin: 0; color: var(--muted-foreground); font-weight: 400; }
.price-helper-fields { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 8.75rem),1fr)); gap: .5rem; }
.price-helper-result { display: flex; flex-wrap: wrap; gap: .5rem 1rem; align-items: center; font-variant-numeric: tabular-nums; }
</style>
