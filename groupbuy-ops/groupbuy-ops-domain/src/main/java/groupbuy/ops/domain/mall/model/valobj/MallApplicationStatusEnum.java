package groupbuy.ops.domain.mall.model.valobj;

import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;

/** 商城入驻的公开状态，待开通期间另行记录联调和开通的进度。 */
public enum MallApplicationStatusEnum {
    PENDING_REVIEW, REJECTED, PENDING_OPEN, OPENED;

    /** 解析可选的列表筛选条件。 */
    public static MallApplicationStatusEnum filter(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return valueOf(value);
        } catch (IllegalArgumentException failure) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }
}
