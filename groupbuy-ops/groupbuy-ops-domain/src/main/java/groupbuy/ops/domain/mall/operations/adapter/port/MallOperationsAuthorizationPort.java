package groupbuy.ops.domain.mall.operations.adapter.port;

import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;

/** 实时核验商城运营人员的商城级授权。 */
public interface MallOperationsAuthorizationPort {
    String SCOPE = "MALL_OPERATIONS";

    /** 核验一名员工在本次商城登录中的运营角色。 */
    Decision verifyOperations(String mallId, String operatorId, String mallSessionId);

    /** 商城返回的运营授权结果及版本。 */
    record Decision(String decision, String permissionVersion) {
        /** 返回可信授权版本，授权无效与核验服务异常分别处理。 */
        public String requireAllowedVersion() {
            if ("LOGIN_INVALID".equals(decision)) {
                throw ShopSsoException.loginInvalid();
            }
            if ("SHOP_ACCESS_DENIED".equals(decision)) {
                throw new ShopSsoException(403, "SHOP_ACCESS_DENIED", "当前无权查看此商城的拼团运营");
            }
            if (!"ALLOWED".equals(decision) || !ShopAuthorization.validValue(permissionVersion)) {
                throw ShopSsoException.unavailable();
            }
            return permissionVersion;
        }
    }
}
