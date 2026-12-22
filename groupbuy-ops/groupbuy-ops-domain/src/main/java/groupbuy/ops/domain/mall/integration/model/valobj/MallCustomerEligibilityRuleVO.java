package groupbuy.ops.domain.mall.integration.model.valobj;

import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;

/** 商城级老带新门槛，日常拼团和大促共用。 */
public record MallCustomerEligibilityRuleVO(int newCustomerDays, int maxCompletedOrders) {
    public static final MallCustomerEligibilityRuleVO DEFAULT = new MallCustomerEligibilityRuleVO(7, 3);

    /** 注册天数最少为 1 天，已完成订单数上限最少为 0 笔。 */
    public MallCustomerEligibilityRuleVO {
        if (newCustomerDays < 1 || maxCompletedOrders < 0) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "老带新门槛不合法");
        }
    }
}
