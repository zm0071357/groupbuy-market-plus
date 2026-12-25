package groupbuy.ops.domain.shop.onboarding.model.valobj;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

/** 商铺申请的待审核、驳回和已开户状态。 */
public enum ShopApplicationStatusEnum {
    PENDING_REVIEW, REJECTED, OPENED;

    /** 未指定状态时返回空，供运营分页查询全部状态。 */
    public static ShopApplicationStatusEnum filter(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return valueOf(value);
        } catch (IllegalArgumentException invalidStatus) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "申请状态无效");
        }
    }
}
