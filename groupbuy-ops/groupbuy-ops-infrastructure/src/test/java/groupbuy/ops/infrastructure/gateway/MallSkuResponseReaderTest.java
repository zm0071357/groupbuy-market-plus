package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MallSkuResponseReaderTest {
    private final MallSkuResponseReader reader = new MallSkuResponseReader(new ObjectMapper());

    @Test
    void searchPreservesMallSkuAndCurrentPrice() {
        var page = reader.search(json("""
                {"code":"0000","data":{"items":[{"skuId":"tea.01","name":"绿茶","specification":"双罐装",
                "originalPrice":109.90,"status":"SELLABLE"}],"nextCursor":"page-2"}}
                """), 20);
        assertEquals("tea.01", page.items().get(0).skuId());
        assertEquals(new BigDecimal("109.90"), page.items().get(0).originalPrice());
        assertEquals("page-2", page.nextCursor());
    }

    @Test
    void missingSkuIsRetryAndExplicitOffShelfIsDefinitive() {
        var result = reader.verify(json("""
                {"code":"0000","data":{"shopEligibility":"ACTIVE","shopEligibilityChangedAt":"2026-12-21T09:00:00Z",
                "items":[{"skuId":"b","status":"OFF_SHELF"}]}}
                """), List.of("a", "b"));
        assertEquals("ACTIVE", result.shopEligibility());
        assertEquals(Instant.parse("2026-12-21T09:00:00Z"), result.shopEligibilityChangedAt());
        assertEquals("RETRY", result.items().get(0).status());
        assertEquals("OFF_SHELF", result.items().get(1).status());
        assertNull(result.allowedPlayTypes());
    }

    @Test
    void explicitEmptyAllowListDeniesEveryPlayType() {
        var result = reader.verify(json("""
                {"code":"0000","data":{"shopEligibility":"ACTIVE","shopEligibilityChangedAt":"2026-12-21T09:00:00Z",
                "allowedPlayTypes":[],"minimumDiscountRatio":0.85,"maximumDiscountAmount":30.00,
                "items":[{"skuId":"a","name":"绿茶","status":"SELLABLE","originalPrice":"95.20"}]}}
                """), List.of("a"));
        assertEquals(List.of(), result.allowedPlayTypes());
        assertEquals(new BigDecimal("0.85"), result.minimumDiscountRatio());
        assertEquals(new BigDecimal("30.00"), result.maximumDiscountAmount());
        assertEquals(new BigDecimal("95.20"), result.items().get(0).originalPrice());
    }

    @Test
    void unknownOrDuplicateIdsAndMissingEligibilityTimestampFailClosed() {
        for (String response : List.of(
                """
                {"code":"0000","data":{"shopEligibility":"ACTIVE","items":[{"skuId":"a","status":"OFF_SHELF"}]}}
                """,
                """
                {"code":"0000","data":{"shopEligibility":"ACTIVE","shopEligibilityChangedAt":"2026-12-21T09:00:00Z",
                "items":[{"skuId":"unknown","status":"OFF_SHELF"}]}}
                """,
                """
                {"code":"0000","data":{"shopEligibility":"ACTIVE","shopEligibilityChangedAt":"2026-12-21T09:00:00Z",
                "items":[{"skuId":"a","status":"OFF_SHELF"},{"skuId":"a","status":"NOT_FOUND"}]}}
                """)) {
            var failure = assertThrows(ShopSsoException.class, () -> reader.verify(json(response), List.of("a")));
            assertEquals(503, failure.status());
            assertEquals("SHOP_SKU_SERVICE_UNAVAILABLE", failure.code());
        }
    }

    private static byte[] json(String response) {
        return response.getBytes(StandardCharsets.UTF_8);
    }
}
