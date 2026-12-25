package groupbuy.market.plus.domain.trade.model.valobj;

import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;

/** 商城免拼开关和每次机会需要的有效订单数。 */
public record SkipGroupPolicyVO(boolean enabled, int threshold) {
    public SkipGroupPolicyVO {
        if (threshold < 1) {
            throw new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo());
        }
    }
}
