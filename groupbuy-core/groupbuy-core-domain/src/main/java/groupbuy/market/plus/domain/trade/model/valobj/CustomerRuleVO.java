package groupbuy.market.plus.domain.trade.model.valobj;

/** 新客注册天数门槛和已完成订单数上限，开团时将这两个门槛存入组队。 */
public record CustomerRuleVO(int newCustomerDays, int maxCompletedOrders) {
    public static final CustomerRuleVO DEFAULT = new CustomerRuleVO(7, 3);

    public CustomerRuleVO {
        if (newCustomerDays < 1 || maxCompletedOrders < 0) {
            throw new IllegalArgumentException("老带新门槛无效");
        }
    }

    /** 升级前的老带新组队没有门槛快照，继续使用历史默认值。 */
    public static CustomerRuleVO fromSnapshot(Integer days, Integer orders) {
        return days == null || orders == null ? DEFAULT : new CustomerRuleVO(days, orders);
    }
}
