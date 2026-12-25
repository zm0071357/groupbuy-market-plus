package groupbuy.ops.domain.mall.integration.model.valobj;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

/** 商城级免拼开关和机会获取门槛，门槛按有效订单笔数计。 */
public record MallSkipGroupThresholdVO(boolean enabled, int requiredOrders) {
    public static final MallSkipGroupThresholdVO DEFAULT = new MallSkipGroupThresholdVO(false, 2);

    /** 兑换一次免拼机会至少需要一笔有效订单。 */
    public MallSkipGroupThresholdVO {
        if (requiredOrders < 1) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "免拼所需订单笔数必须大于零");
        }
    }
}
