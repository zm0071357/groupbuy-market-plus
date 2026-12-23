package groupbuy.ops.infrastructure.dao.po;

/** 商城免拼设置表中的开关和有效订单笔数门槛。 */
public record MallSkipGroupThresholdPO(boolean enabled, int requiredOrders) {}
