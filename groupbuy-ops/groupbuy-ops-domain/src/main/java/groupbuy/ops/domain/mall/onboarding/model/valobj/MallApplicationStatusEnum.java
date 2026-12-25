package groupbuy.ops.domain.mall.onboarding.model.valobj;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

/** 商城申请的存储状态。对外使用新业务状态名称，沿用原状态值兼容历史数据。 */
public enum MallApplicationStatusEnum {
    PENDING_REVIEW, REJECTED, PENDING_OPEN, OPENED;

    /** 返回审核页和开发者中心展示的接入状态。 */
    public String publicStatus() {
        return switch (this) {
            case PENDING_OPEN -> "PENDING_ACTIVATION";
            case OPENED -> "ACTIVE";
            default -> name();
        };
    }

    /** 解析可选的列表筛选条件。 */
    public static MallApplicationStatusEnum filter(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return switch (value) {
                case "PENDING_ACTIVATION" -> PENDING_OPEN;
                case "ACTIVE" -> OPENED;
                default -> valueOf(value);
            };
        } catch (IllegalArgumentException failure) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
    }
}
