package groupbuy.ops.domain.shop.access.model.valobj;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import java.util.Objects;

/** 商城对一次登录、员工和目标店铺给出的当前授权结果。 */
public record ShopAuthorization(String decision, String permission, String permissionVersion,
                                String shopEligibility, String shopEligibilityVersion, String shopName) {

    /** 校验授权结果完整性，并将明确拒绝和授权服务异常分别处理。 */
    public ShopAuthorization requireAllowed() {
        if ("LOGIN_INVALID".equals(decision)) {
            throw ShopSsoException.loginInvalid();
        }
        if ("SHOP_ACCESS_DENIED".equals(decision)) {
            throw ShopSsoException.accessDenied();
        }
        if (!"ALLOWED".equals(decision)
                || !("VIEW".equals(permission) || "MANAGE".equals(permission))
                || !("ACTIVE".equals(shopEligibility) || "SUSPENDED".equals(shopEligibility))
                || !validValue(permissionVersion) || !validValue(shopEligibilityVersion) || !validName(shopName)) {
            throw ShopSsoException.unavailable();
        }
        return this;
    }

    /** 授权档位及资格当前值和版本均需与进入时一致。 */
    public boolean sameGrant(ShopAuthorization current) {
        return Objects.equals(permission, current.permission)
                && Objects.equals(permissionVersion, current.permissionVersion)
                && Objects.equals(shopEligibility, current.shopEligibility)
                && Objects.equals(shopEligibilityVersion, current.shopEligibilityVersion);
    }

    public boolean suspended() {
        return "SUSPENDED".equals(shopEligibility);
    }

    /** 暂停资格后只保留查看能力，原授权档位用于判断下次核验是否变化。 */
    public String effectivePermission() {
        return suspended() ? "VIEW" : permission;
    }

    /** 对协议中的不透明标识做长度和空白校验，原值用于后续精确匹配。 */
    public static boolean validValue(String value) {
        return validName(value) && value.equals(value.strip());
    }

    private static boolean validName(String value) {
        return value != null && !value.isBlank() && value.codePointCount(0, value.length()) <= 128
                && value.codePoints().noneMatch(ch -> Character.isISOControl(ch) || ch >= 0xD800 && ch <= 0xDFFF);
    }
}
