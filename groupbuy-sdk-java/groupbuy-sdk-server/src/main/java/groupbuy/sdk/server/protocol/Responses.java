package groupbuy.sdk.server.protocol;

import groupbuy.sdk.model.*;
import java.math.BigDecimal;
import java.util.*;
import static groupbuy.sdk.protocol.Checks.*;

/** 商城业务实现的输出检查。违反协议时按服务不可用处理，禁止替商城猜测。 */
public final class Responses {
    private Responses() {}
    private static void eligible(String value) {
        require("ACTIVE".equals(value) || "SUSPENDED".equals(value), "shopEligibility");
    }
    private static boolean allowed(String value) {
        require(Arrays.asList("ALLOWED","LOGIN_INVALID","SHOP_ACCESS_DENIED").contains(value), "decision");
        return "ALLOWED".equals(value);
    }
    public static OperationsGrant operations(OperationsGrant g) {
        if (allowed(g.getDecision())) id(g.getPermissionVersion(),128,"permissionVersion");
        return g;
    }
    public static ShopGrant shop(ShopGrant g) {
        if (allowed(g.getDecision())) {
            eligible(g.getShopEligibility());
            require("VIEW".equals(g.getPermission()) || "MANAGE".equals(g.getPermission()), "permission");
            id(g.getPermissionVersion(),128,"permissionVersion");
            id(g.getShopEligibilityVersion(),128,"shopEligibilityVersion");
            id(g.getShopName(),128,"shopName");
        }
        return g;
    }
    public static ShopBatch directory(ShopBatch result, List<String> ids) {
        Set<String> requested = new HashSet<>(ids);
        for (ShopInfo shop : result.getItems()) {
            require(requested.remove(shop.getExternalShopId()), "externalShopId");
            id(shop.getShopName(),128,"shopName");
            eligible(shop.getShopEligibility());
        }
        return result;
    }
    public static SkuPage search(SkuPage page, int limit) {
        require(page.getItems().size() <= limit, "limit");
        require(page.getNextCursor() == null || page.getNextCursor().length() <= 256, "nextCursor");
        Set<String> seen = new HashSet<>();
        for (Sku item : page.getItems()) {
            require(seen.add(item.getSkuId()) && "SELLABLE".equals(item.getStatus()), "skuId/status");
            sku(item);
        }
        return page;
    }
    public static SkuVerification verify(SkuVerification result, List<String> ids) {
        eligible(result.getShopEligibility());
        require(result.getShopEligibilityChangedAt() != null,"shopEligibilityChangedAt");
        Set<String> requested = new HashSet<>(ids);
        for (Sku item : result.getItems()) {
            require(requested.remove(item.getSkuId()), "skuId");
            sku(item);
        }
        if (result.getAllowedPlayTypes() != null) {
            Set<String> allowed = new HashSet<>(Arrays.asList("ORDINARY","LADDER","OLD_BRINGS_NEW","SKIP_GROUP"));
            for (String play : result.getAllowedPlayTypes()) require(allowed.remove(play), "allowedPlayTypes");
        }
        BigDecimal ratio = result.getMinimumDiscountRatio();
        if (ratio != null) require(ratio.signum() >= 0 && ratio.compareTo(BigDecimal.ONE) <= 0
                && ratio.scale() <= 6, "minimumDiscountRatio");
        if (result.getMaximumDiscountAmount() != null) money(result.getMaximumDiscountAmount(), false);
        return result;
    }
    private static void money(BigDecimal amount, boolean positive) {
        require(amount != null && amount.signum() >= (positive ? 1 : 0) && amount.scale() <= 2
                && amount.compareTo(new BigDecimal("999999.99")) <= 0, "商品金额");
    }
    private static void sku(Sku sku) {
        require(sku.getSkuId().matches("[A-Za-z0-9][A-Za-z0-9._-]{0,31}"), "skuId");
        require(Arrays.asList("SELLABLE","OFF_SHELF","NOT_FOUND","OUT_OF_SCOPE","RETRY").contains(sku.getStatus()), "status");
        if ("SELLABLE".equals(sku.getStatus())) {
            money(sku.getOriginalPrice(),true);
            id(sku.getName(),128,"name");
            require(sku.getSpecification() == null || sku.getSpecification().length() <= 128,"specification");
            if (sku.getImageUrl() != null) {
                java.net.URI uri = java.net.URI.create(sku.getImageUrl());
                require(sku.getImageUrl().length() <= 1024 && "https".equals(uri.getScheme())
                        && uri.getHost() != null && uri.getRawUserInfo() == null, "imageUrl");
            }
        }
    }
    public static CustomerProfile customer(CustomerProfile result) {
        require(result.getCompletedOrderCount() == null || result.getCompletedOrderCount() >= 0,"completedOrderCount");
        if (result.getAudienceTagIds() != null) {
            for (String id : result.getAudienceTagIds()) require(id.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}"),"tagId");
        }
        return result;
    }
}
