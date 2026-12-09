package groupbuy.ops.domain.mall.model.valobj;

import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;

/** 商城入驻的目录权限及运营操作所需授权。 */
public enum MallOnboardingPermissionEnum {
    DIRECTORY("onboarding"),
    MENU("onboarding:application"),
    LIST("onboarding:application:list"),
    REVIEW("onboarding:application:review"),
    // 沿用历史权限码，实际能力为正式开通商城。
    OPEN("onboarding:application:commission", RoleCodeEnum.SUPER_ADMIN);

    private final String code;
    private final RoleCodeEnum requiredRole;

    MallOnboardingPermissionEnum(String code) {
        this(code, null);
    }

    MallOnboardingPermissionEnum(String code, RoleCodeEnum requiredRole) {
        this.code = code;
        this.requiredRole = requiredRole;
    }

    /** 返回已发布的权限码，供会话视图和权限配置使用。 */
    public String code() {
        return code;
    }

    /** 按当前运营会话校验权限，开通操作还要求超级管理员身份。 */
    public void require(SessionIdentityVO actor) {
        actor.requirePermission(code);
        if (requiredRole != null && !actor.roles().contains(requiredRole)) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
    }
}
