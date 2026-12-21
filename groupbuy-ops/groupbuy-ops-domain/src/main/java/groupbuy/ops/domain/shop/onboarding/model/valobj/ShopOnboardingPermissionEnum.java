package groupbuy.ops.domain.shop.onboarding.model.valobj;

import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;

/** 商铺入驻的运营查看和审核权限。 */
public enum ShopOnboardingPermissionEnum {
    MENU("onboarding:shop-application"),
    LIST("onboarding:shop-application:list"),
    REVIEW("onboarding:shop-application:review");

    private final String code;

    ShopOnboardingPermissionEnum(String code) {
        this.code = code;
    }

    /** 返回当前会话和权限目录使用的权限码。 */
    public String code() {
        return code;
    }

    /** 校验运营会话持有指定权限。 */
    public void require(SessionIdentityVO actor) {
        actor.requirePermission(code);
    }
}
