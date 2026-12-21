package groupbuy.ops.domain.shop.access.model.valobj;

/** 绑定商城核验范围和核心店铺归属的单店会话。 */
public record ShopWorkspaceSession(ShopSsoGrant grant, String mallName, String shopName) {
    public String mallId() {
        return grant.mallId();
    }

    /** 业务接口沿用 merchantId 字段，值为商城提供的店铺编号。 */
    public String merchantId() {
        return grant.externalShopId();
    }

    public String permission() {
        return grant.authorization().effectivePermission();
    }

    public String shopEligibility() {
        return grant.authorization().shopEligibility();
    }
}
