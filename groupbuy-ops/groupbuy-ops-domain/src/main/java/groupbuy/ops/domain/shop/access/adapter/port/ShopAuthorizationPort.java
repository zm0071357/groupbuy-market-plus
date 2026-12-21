package groupbuy.ops.domain.shop.access.adapter.port;

import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;

/** 向所属商城实时核验员工登录、单店权限和拼团资格。 */
public interface ShopAuthorizationPort {
    /** 核验失败或返回不完整时抛出授权服务不可用，业务拒绝由结果表达。 */
    ShopAuthorization verify(String mallId, String operatorId, String mallSessionId, String externalShopId);
}
