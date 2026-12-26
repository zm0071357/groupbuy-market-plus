package groupbuy.sdk.server.provider;

import groupbuy.sdk.model.*;

/** 按本次请求范围返回店铺资料。 */
public interface ShopDirectoryProvider {
    ShopBatch findShops(ShopBatchQuery query);
}
