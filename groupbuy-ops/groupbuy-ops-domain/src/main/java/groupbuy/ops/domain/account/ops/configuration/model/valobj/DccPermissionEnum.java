package groupbuy.ops.domain.account.ops.configuration.model.valobj;

import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

/** 全局 DCC 菜单、查询和管理员写入权限。 */
public enum DccPermissionEnum {
    DIRECTORY("config"),
    MENU("config:dcc"),
    LIST("config:dcc:list"),
    UPDATE("config:dcc:update");

    private final String code;

    DccPermissionEnum(String code) {
        this.code = code;
    }

    /** 返回 OPS 使用的权限码。 */
    public String code() {
        return code;
    }

    /** 校验当前会话中的权限和写入角色。 */
    public void require(SessionIdentityVO actor) {
        actor.requirePermission(code);
        if (!shouldPublish(actor)) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
    }

    /** 写入权限只向超级管理员会话发布。 */
    public boolean shouldPublish(SessionIdentityVO actor) {
        return this != UPDATE || actor.roles().contains(RoleCodeEnum.SUPER_ADMIN);
    }
}
