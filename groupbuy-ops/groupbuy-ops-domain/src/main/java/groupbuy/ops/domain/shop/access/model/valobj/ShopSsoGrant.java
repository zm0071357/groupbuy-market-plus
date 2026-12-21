package groupbuy.ops.domain.shop.access.model.valobj;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;

/** 一次由商城发起的单店授权，存储签发时的版本基准。 */
public record ShopSsoGrant(String mallId, String operatorId, String mallSessionId, String externalShopId,
                           ShopAuthorization authorization) {

    /** 只有商城账号和请求中的不透明标识有效时才开始核验。 */
    public static void requireValidIds(String mallId, String operatorId, String mallSessionId, String externalShopId) {
        if (mallId == null || !mallId.matches("[a-z0-9][a-z0-9_-]{0,31}")
                || !ShopAuthorization.validValue(operatorId) || !ShopAuthorization.validValue(mallSessionId)
                || !ShopAuthorization.validValue(externalShopId)) {
            throw ShopSsoException.invalidRequest();
        }
    }
}
