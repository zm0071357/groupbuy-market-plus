package groupbuy.ops.domain.activity.model.valobj;

/** 活动老带新新客门槛，分别以注册天数和已完成订单笔数计。 */
public record ActivityCustomerRule(int newDays, int maxCompletedOrders) {
    public static final ActivityCustomerRule DEFAULT = new ActivityCustomerRule(7, 3);

    /** 为省略的字段补齐默认值，显式零值保留给业务校验。 */
    public static ActivityCustomerRule withDefaults(Integer days, Integer orders) {
        return new ActivityCustomerRule(days == null ? DEFAULT.newDays : days,
                orders == null ? DEFAULT.maxCompletedOrders : orders);
    }

    /** 首版支持至少一天的注册门槛和非负的订单上限。 */
    public boolean isValid() {
        return newDays >= 1 && maxCompletedOrders >= 0;
    }
}
