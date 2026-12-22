package groupbuy.ops.domain.activity.daily.adapter.port;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 按单店查询商城商品事实，供商家选品和排期开场复核复用。 */
public interface ShopSkuPort {
    /** 搜索本店当前可售的 SKU，游标由商城生成。 */
    Page search(String mallId, String externalShopId, String keyword, String cursor, int limit);

    /** 批量复核 SKU 和店铺资格。失败只影响当前调用，逐条的待重试结果保留在列表中。 */
    Verification verify(String mallId, String externalShopId, List<String> skuIds);

    /** 旧版报名沿用原商品来源，商城配置了 SKU 服务时还须读取店铺玩法限制。 */
    Optional<Verification> verifyIfConfigured(String mallId, String externalShopId, List<String> skuIds);

    /** 商品服务不可用时的统一重试结果。 */
    static ShopSsoException unavailable() {
        return new ShopSsoException(503, "SHOP_SKU_SERVICE_UNAVAILABLE", "商城商品服务暂不可用，请稍后重试");
    }

    /** 商城商品事实。非可售 SKU 只提供编号和状态。 */
    record Sku(String skuId, String name, String specification, String imageUrl, BigDecimal originalPrice, String status) {}

    /** 搜索结果，没有下一页时游标为空。 */
    record Page(List<Sku> items, String nextCursor) {}

    /**
     * 复核结果及商城经营边界。空玩法列表表示商城关闭全部玩法，null 表示商城未额外限制。
     * 资格变化时间使用 UTC 时间点，比例取 0 到 1，最大优惠金额以元计。
     */
    record Verification(String shopEligibility, List<Sku> items, List<String> allowedPlayTypes,
                        BigDecimal minimumDiscountRatio, BigDecimal maximumDiscountAmount,
                        Instant shopEligibilityChangedAt) {}
}
