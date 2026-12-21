package groupbuy.ops.domain.account.merchant.model.valobj;

/** 商家平台账号类别及其业务权限。 */
public enum AccountRoleEnum {
    MALL_DEVELOPER,
    MERCHANT;

    /** 首批商城入驻只允许商城开发者发起。 */
    public boolean canApplyForMallOnboarding() {
        return this == MALL_DEVELOPER;
    }
}
