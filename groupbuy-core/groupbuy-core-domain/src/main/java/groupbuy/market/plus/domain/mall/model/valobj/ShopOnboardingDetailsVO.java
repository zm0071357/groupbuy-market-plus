package groupbuy.market.plus.domain.mall.model.valobj;

/** 商城提交给开放平台的商铺资料。补交时沿用原店铺标识。 */
public record ShopOnboardingDetailsVO(String externalShopId, String shopName, String phone, String email, Long version) {
}
