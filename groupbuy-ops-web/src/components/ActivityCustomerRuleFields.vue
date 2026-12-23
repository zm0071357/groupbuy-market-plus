<script setup lang="ts">
import { maxActivityCustomerRuleValue } from '../api/activity-customer-rule'

const newDays = defineModel<number | ''>('newDays', { required: true })
const maxCompletedOrders = defineModel<number | ''>('maxCompletedOrders', { required: true })
</script>

<template>
  <div class="activity-customer-rule">
    <p class="activity-customer-rule-note">同时满足以下两个条件的用户为新客。</p>
    <div class="activity-customer-rule-fields">
      <label class="field-label">账号注册未满（天）
        <input v-model.number="newDays" class="field-input" type="number" inputmode="numeric"
          required min="1" :max="maxActivityCustomerRuleValue" step="1" />
      </label>
      <label class="field-label">已完成订单数上限（笔）
        <input v-model.number="maxCompletedOrders" class="field-input" type="number" inputmode="numeric"
          required min="0" :max="maxActivityCustomerRuleValue" step="1" />
      </label>
    </div>
  </div>
</template>

<style scoped>
.activity-customer-rule { display: grid; gap: .75rem; min-width: 0; }
.activity-customer-rule-note { margin: 0; color: var(--muted-foreground); }
.activity-customer-rule-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .75rem 1rem; }
.activity-customer-rule-fields .field-input { min-width: 0; width: 100%; }
@media (max-width: 650px) {
  .activity-customer-rule-fields { grid-template-columns: minmax(0, 1fr); }
}
</style>
