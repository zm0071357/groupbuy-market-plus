package groupbuy.ops.infrastructure.dao.po;

/** 当前授权所关联的商铺账号、归属商城和商城侧店铺资料。 */
public record ShopMembershipPO(long shopAccountId, String mallId, String externalShopId, String shopName) {
}
