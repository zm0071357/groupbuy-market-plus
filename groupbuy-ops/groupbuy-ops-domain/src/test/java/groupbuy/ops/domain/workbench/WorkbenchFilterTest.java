package groupbuy.ops.domain.workbench;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class WorkbenchFilterTest {
    @Test
    void browsingDefaultsToSevenDaysAndExactOrderIgnoresDate() {
        var now = Instant.parse("2027-01-08T02:00:00Z");
        var browse = WorkbenchFilter.trade(null, null, null, null, null, null, null, 1, 20, now);
        assertEquals(Instant.parse("2027-01-01T02:00:00Z"), browse.from());
        assertEquals(now, browse.to());
        var exact = WorkbenchFilter.trade("shop-a", null, null, "ORDER-1", null, now, now, 1, 20, now);
        assertNull(exact.from());
        assertNull(exact.to());
        assertEquals("shop-a", exact.merchantId());
    }

    @Test
    void keepsTheMallShopIdIntactForTradeQueries() {
        var now = Instant.parse("2027-01-08T02:00:00Z");
        String shopId = "青禾/,#+" + "🫖".repeat(122);
        var filter = WorkbenchFilter.trade(shopId, null, null, null, null, null, null, 1, 20, now);
        assertEquals(shopId, filter.merchantId());
        assertThrows(RuntimeException.class,
                () -> WorkbenchFilter.trade(shopId + "茶", null, null, null, null, null, null, 1, 20, now));
    }

    @Test
    void limitsDateWindowAndRejectsMalformedOrderNumbers() {
        var now = Instant.parse("2027-01-08T02:00:00Z");
        assertThrows(RuntimeException.class, () -> WorkbenchFilter.trade(null, null, null, "a/b", null, null, null, 1, 20, now));
        assertThrows(RuntimeException.class, () -> WorkbenchFilter.trade(null, null, null, null, null, now, now, 1, 20, now));
    }
}
