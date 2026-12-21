package groupbuy.ops.domain.shop.onboarding.model.valobj;

/** 账号有权查看的归属商城及其商铺经营关系。 */
public record AuthorizedShopVO(long shopAccountId, String mallId, String externalShopId, String shopName) {
}
