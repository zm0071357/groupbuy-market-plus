package groupbuy.sdk.server.provider;

import groupbuy.sdk.model.*;

/** 实时查询商品，不缓存平台价格。 */
public interface SkuProvider {
    SkuPage search(SkuSearchQuery query);
    SkuVerification verify(SkuVerifyQuery query);
}
