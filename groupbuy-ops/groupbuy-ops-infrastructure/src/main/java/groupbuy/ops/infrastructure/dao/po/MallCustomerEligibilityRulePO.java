package groupbuy.ops.infrastructure.dao.po;

/** 商城老带新配置表的两项整数门槛。 */
public record MallCustomerEligibilityRulePO(int newCustomerDays, int maxCompletedOrders) {
}
