package groupbuy.ops.domain.account.ops.model.valobj;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

/** 运营入口及其可管理的商城归属。 */
public enum OpsPlatformEnum {
    EXTERNAL,
    INTERNAL;

    public static final String INTERNAL_PERMISSION = "platform:internal:access";

    /** 使用当前角色授权判断是否可进入相应平台。 */
    public void requireAccess(SessionIdentityVO identity) {
        if (identity.roles().contains(RoleCodeEnum.INTERNAL_DEVELOPER)
                && (this != INTERNAL || identity.roles().size() != 1)) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
        if (this == INTERNAL) {
            identity.requirePermission(INTERNAL_PERMISSION);
        }
    }
}
