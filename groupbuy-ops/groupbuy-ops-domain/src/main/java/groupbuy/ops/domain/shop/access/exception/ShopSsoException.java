package groupbuy.ops.domain.shop.access.exception;

/** 商铺会话用例可对外公开的失败结果。 */
public final class ShopSsoException extends RuntimeException {
    private final int status;
    private final String code;

    public ShopSsoException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public boolean isAuthorizationRejection() {
        return status == 401 || status == 403;
    }

    public static ShopSsoException invalidRequest() {
        return new ShopSsoException(400, "SHOP_SSO_INVALID_REQUEST", "商铺跳转请求参数无效");
    }

    public static ShopSsoException loginInvalid() {
        return new ShopSsoException(401, "MALL_LOGIN_INVALID", "商城登录已失效，请回商城重新登录");
    }

    public static ShopSsoException accessDenied() {
        return new ShopSsoException(403, "SHOP_ACCESS_DENIED", "当前无权访问此店铺");
    }

    public static ShopSsoException shopSuspended() {
        return new ShopSsoException(403, "SHOP_ONBOARDING_SUSPENDED", "店铺已暂停拼团资格");
    }

    public static ShopSsoException launchInvalid() {
        return new ShopSsoException(401, "SHOP_LAUNCH_INVALID", "跳转凭证已失效，请回商城后台重新进入拼团管理");
    }

    public static ShopSsoException sessionInvalid() {
        return new ShopSsoException(401, "SHOP_SESSION_INVALID", "店铺会话已失效，请回商城后台重新进入拼团管理");
    }

    public static ShopSsoException authorizationChanged() {
        return new ShopSsoException(403, "SHOP_AUTHORIZATION_CHANGED", "店铺授权已变化，请回商城后台重新进入拼团管理");
    }

    public static ShopSsoException unavailable() {
        return new ShopSsoException(503, "SHOP_AUTHORIZATION_UNAVAILABLE", "暂时无法核验商城授权，请稍后重试");
    }

    public static ShopSsoException workspaceUnavailable() {
        return new ShopSsoException(503, "SHOP_WORKSPACE_UNAVAILABLE", "拼团工作区暂不可用，请稍后重试");
    }
}
