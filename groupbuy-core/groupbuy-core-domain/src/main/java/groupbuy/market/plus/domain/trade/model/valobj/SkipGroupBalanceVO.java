package groupbuy.market.plus.domain.trade.model.valobj;

/** 免拼机会与累计进度，商城按用户累计，历史账户保留来源和渠道。 */
public record SkipGroupBalanceVO(long available, long ordersUntilNext) {

    /** 默认每两笔有效订单换一次机会。 */
    public static SkipGroupBalanceVO from(long earned, long held, long used) {
        return from(earned, held, used, 2);
    }

    /** 按商城门槛计算余额，已占用和已消耗机会计入实际欠账。 */
    public static SkipGroupBalanceVO from(long earned, long held, long used, int requiredOrders) {
        long available = Math.max(0, earned / requiredOrders - held - used);
        long next = requiredOrders * (available + held + used + 1) - earned;
        return new SkipGroupBalanceVO(available, next);
    }
}
