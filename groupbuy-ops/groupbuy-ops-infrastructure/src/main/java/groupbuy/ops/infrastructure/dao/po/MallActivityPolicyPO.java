package groupbuy.ops.infrastructure.dao.po;

/** 商城活动规则的持久化数据，分别保存玩法和优惠策略的位掩码。 */
public record MallActivityPolicyPO(int playMask, int discountMask) {}
