package groupbuy.sdk.server.provider;

import groupbuy.sdk.model.*;

/** 员工实时授权。 */
public interface AuthorizationProvider {
    ShopGrant verifyShop(ShopGrantQuery query);
    OperationsGrant verifyOperations(OperationsGrantQuery query);
}
