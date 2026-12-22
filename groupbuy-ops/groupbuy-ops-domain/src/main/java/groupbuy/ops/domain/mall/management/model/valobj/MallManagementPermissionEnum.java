package groupbuy.ops.domain.mall.management.model.valobj;

import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;

/** 沿用已接入商城的权限码并声明管理员专属操作。 */
public enum MallManagementPermissionEnum {
    MENU("config:mall", false),
    LIST("config:mall:list", false),
    RENAME("config:mall:update", false),
    GAMEPLAY("config:mall:gameplay", false),
    REGISTER("config:mall:register", true),
    ENABLE("config:mall:enable", true),
    ROTATE("config:mall:rotate-credential", true);

    private final String code;
    private final boolean superAdminOnly;

    MallManagementPermissionEnum(String code, boolean superAdminOnly) {
        this.code = code;
        this.superAdminOnly = superAdminOnly;
    }

    /** 返回客户端使用的运营权限码。 */
    public String code() {
        return code;
    }

    /** 校验当前操作者的有效权限和必要角色。 */
    public void require(SessionIdentityVO actor) {
        actor.requirePermission(code);
        if (!shouldPublish(actor)) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
    }

    /** 过滤会话响应里可用于展示的权限。 */
    public boolean shouldPublish(SessionIdentityVO actor) {
        if (actor.roles().contains(RoleCodeEnum.SUPER_ADMIN)) {
            return true;
        }
        return this == GAMEPLAY ? actor.roles().contains(RoleCodeEnum.OPERATOR) : !superAdminOnly;
    }
}
