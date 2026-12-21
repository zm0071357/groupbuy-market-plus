package groupbuy.ops.domain.mall.onboarding.model.valobj;

import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;

/** 商城入驻的目录权限及运营操作所需授权。 */
public enum MallOnboardingPermissionEnum {
    DIRECTORY("onboarding"),
    MENU("onboarding:application"),
    LIST("onboarding:application:list"),
    REVIEW("onboarding:application:review");

    private final String code;

    MallOnboardingPermissionEnum(String code) {
        this.code = code;
    }

    /** 返回已发布的权限码，供会话视图和权限配置使用。 */
    public String code() {
        return code;
    }

    /** 按当前运营会话校验入驻权限。 */
    public void require(SessionIdentityVO actor) {
        actor.requirePermission(code);
    }
}
