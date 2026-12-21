package groupbuy.ops.domain.mall.operations.adapter.port;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;

import java.util.List;
import java.util.Map;

/** 向商城按页查询已关联店铺的最新展示资料和资格。 */
public interface MallShopDirectoryPort {
    /** 批量查询指定外部店铺，只返回属于请求范围且资料完整的结果。 */
    Map<String, ShopMetadata> lookup(String mallId, List<String> externalShopIds);

    /** 商城所提供的店铺名称与当前拼团资格。 */
    record ShopMetadata(String shopName, String shopEligibility) {}

    /** 商城目录偶发故障可由调用方以最近快照降级。 */
    static ShopSsoException unavailable() {
        return new ShopSsoException(503, "SHOP_DIRECTORY_UNAVAILABLE", "暂时无法查询商城店铺资料");
    }
}
