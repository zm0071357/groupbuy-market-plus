package groupbuy.ops.domain.shopsso;

/** 绑定商城核验范围和核心店铺归属的单店会话。 */
public record ShopWorkspaceSession(ShopSsoGrant grant, String merchantId, String mallName, String shopName) {
    public String mallId() {
        return grant.mallId();
    }

    public String permission() {
        return grant.authorization().effectivePermission();
    }

    public String shopEligibility() {
        return grant.authorization().shopEligibility();
    }
}
