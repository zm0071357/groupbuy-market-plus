package groupbuy.sdk.example;

import groupbuy.sdk.model.*;
import groupbuy.sdk.server.provider.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 演练数据只允许指定测试店和员工。实际商城接入自己的账号、店铺与商品系统。 */
@Component
@org.springframework.context.annotation.Profile("!test-notify")
public class ExampleProviders implements AuthorizationProvider, ShopDirectoryProvider, SkuProvider {
    static final String SHOP = "qinghe-01", SKU = "TEA-001";
    private final String session;

    public ExampleProviders(@Value("${EXAMPLE_EMPLOYEE_SESSION:}") String session) {
        this.session = session;
    }

    private boolean allowed(String operator, String id) {
        return !session.isBlank() && session.equals(id) && "staff-01".equals(operator);
    }

    @Override public ShopGrant verifyShop(ShopGrantQuery q) {
        if (!allowed(q.getOperatorId(),q.getMallSessionId())) return ShopGrant.builder().decision("LOGIN_INVALID").build();
        if (!SHOP.equals(q.getExternalShopId())) return ShopGrant.builder().decision("SHOP_ACCESS_DENIED").build();
        return new ShopGrant("ALLOWED","MANAGE","1","ACTIVE","1","清和茶铺");
    }
    @Override public OperationsGrant verifyOperations(OperationsGrantQuery q) {
        return allowed(q.getOperatorId(),q.getMallSessionId()) ? new OperationsGrant("ALLOWED","1")
                : new OperationsGrant("LOGIN_INVALID",null);
    }
    @Override public ShopBatch findShops(ShopBatchQuery q) {
        return new ShopBatch(q.getExternalShopIds().contains(SHOP)
                ? List.of(new ShopInfo(SHOP,"清和茶铺","ACTIVE")) : List.of());
    }
    private Sku product() { return Sku.builder().skuId(SKU).name("清和茶礼").originalPrice(new BigDecimal("99.00")).status("SELLABLE").build(); }
    @Override public SkuPage search(SkuSearchQuery q) {
        return new SkuPage(SHOP.equals(q.getExternalShopId()) && q.getCursor() == null ? List.of(product()) : List.of(), null);
    }
    @Override public SkuVerification verify(SkuVerifyQuery q) {
        boolean ours = SHOP.equals(q.getExternalShopId());
        return SkuVerification.builder().shopEligibility(ours ? "ACTIVE" : "SUSPENDED")
                .shopEligibilityChangedAt(Instant.parse("2026-12-01T00:00:00Z"))
                .items(q.getSkuIds().stream().map(id -> ours && SKU.equals(id) ? product()
                        : Sku.builder().skuId(id).status("NOT_FOUND").build()).toList()).build();
    }
}
