export interface ActivityCustomerRule {
  customerNewDays?: number | null
  customerMaxCompletedOrders?: number | null
}

export const activityCustomerRuleDefaults = { customerNewDays: 7, customerMaxCompletedOrders: 3 } as const
export const maxActivityCustomerRuleValue = 2_147_483_647
export const activityCustomerRuleError = '注册天数须为正整数，已完成订单数上限须为非负整数。'

function isRuleValue(value: unknown, minimum: number): value is number {
  return typeof value === 'number' && Number.isInteger(value) && value >= minimum && value <= maxActivityCustomerRuleValue
}

export function readActivityCustomerRule(customerNewDays: unknown, customerMaxCompletedOrders: unknown) {
  if (!isRuleValue(customerNewDays, 1) || !isRuleValue(customerMaxCompletedOrders, 0)) return null
  return { customerNewDays, customerMaxCompletedOrders }
}
