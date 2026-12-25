package groupbuy.ops.domain.activity.daily.service;

import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShopDailyRulesTest {
    @Test
    void rejectsStandaloneSkipGroupEvenWithoutVirtualGroup() {
        var draft = new ShopDailyActivity.Spec("sku-1", "绿茶", "SKIP_GROUP", start, end, 30, 2,
                List.of(new ShopDailyActivity.Tier(1, money("80"), null)), money("80"));
        assertThrows(ShopSsoException.class, () -> ShopDailyRules.validateShape(draft));
    }

    private final Instant start = Instant.parse("2027-01-01T10:00:00Z");
    private final Instant end = start.plusSeconds(3600);

    @Test
    void acceptsSavedPricesAcrossTiersAndRejectsPricesViolatingMallLimit() {
        var draft = new ShopDailyActivity.Spec("sku-1", "青茶", "LADDER", start, end, 30, 2, List.of(
                new ShopDailyActivity.Tier(3, money("89"), money("85")),
                new ShopDailyActivity.Tier(5, money("79"), money("75"))), null);
        assertDoesNotThrow(() -> ShopDailyRules.validate(draft, money("100"), List.of("LADDER"), money("0.75"), money("25")));
        assertThrows(ShopSsoException.class,
                () -> ShopDailyRules.validate(draft, money("100"), List.of("LADDER"), money("0.76"), null));
    }

    @Test
    void discountFloorUsesTheSameCentRoundingAsTheDisplayedPrice() {
        var draft = new ShopDailyActivity.Spec("sku-1", "青茶", "ORDINARY", start, end, 30, 2,
                List.of(new ShopDailyActivity.Tier(3, money("89.99"), null)), null);
        assertDoesNotThrow(() -> ShopDailyRules.validate(draft, money("99.99"), null, money("0.90"), null));
    }

    @Test
    void lateRestorationRequiresReschedulingEvenWhenMallIsActiveAtTheTimeOfTheJob() {
        assertTrue(ShopDailyRules.missedOpening(start, "ACTIVE", start));
        assertTrue(ShopDailyRules.missedOpening(start, "ACTIVE", start.plusSeconds(1)));
        assertTrue(ShopDailyRules.missedOpening(start, "SUSPENDED", start.minusSeconds(1)));
        assertFalse(ShopDailyRules.missedOpening(start, "ACTIVE", start.minusSeconds(1)));
    }

    @Test
    void rejectsDifferentOrUnorderedTierAmounts() {
        var draft = new ShopDailyActivity.Spec("sku-1", "绿茶", "LADDER", start, end, 30, 2, List.of(
                new ShopDailyActivity.Tier(3, money("80"), null),
                new ShopDailyActivity.Tier(5, money("89"), null)), null);
        assertThrows(ShopSsoException.class, () -> ShopDailyRules.validate(draft, money("100"), null, null, null));
    }

    @Test
    void requiresVirtualGroupMinimumBelowTheTargetAndAtLeastTwo() {
        for (Integer minimum : List.of(1, 3, 4)) {
            var draft = new ShopDailyActivity.Spec("sku-1", "绿茶", "ORDINARY", start, end, 30, 2,
                    List.of(new ShopDailyActivity.Tier(3, money("80"), null, minimum)), null);
            assertThrows(ShopSsoException.class, () -> ShopDailyRules.validateShape(draft));
        }
        var enabled = new ShopDailyActivity.Spec("sku-1", "绿茶", "ORDINARY", start, end, 30, 2,
                List.of(new ShopDailyActivity.Tier(3, money("80"), null, 2)), null);
        assertDoesNotThrow(() -> ShopDailyRules.validateShape(enabled));
        var skip = new ShopDailyActivity.Spec("sku-1", "绿茶", "SKIP_GROUP", start, end, 30, 2,
                List.of(new ShopDailyActivity.Tier(1, money("80"), null, 2)), money("80"));
        assertThrows(ShopSsoException.class, () -> ShopDailyRules.validateShape(skip));
    }

    @Test
    void defaultsAndValidatesActivityCustomerThresholdsOnlyForOldBringsNew() {
        var tiers = List.of(new ShopDailyActivity.Tier(3, money("80"), null));
        var defaults = new ShopDailyActivity.Spec("sku-1", "绿茶", "OLD_BRINGS_NEW", start, end, 30, 2, tiers, null);
        assertEquals(7, defaults.customerNewDays());
        assertEquals(3, defaults.customerMaxCompletedOrders());
        var custom = new ShopDailyActivity.Spec("sku-1", "绿茶", "OLD_BRINGS_NEW", start, end, 30, 2, tiers, null, 1, 0);
        assertDoesNotThrow(() -> ShopDailyRules.validateShape(custom));
        var invalid = new ShopDailyActivity.Spec("sku-1", "绿茶", "OLD_BRINGS_NEW", start, end, 30, 2, tiers, null, 0, -1);
        assertThrows(ShopSsoException.class, () -> ShopDailyRules.validateShape(invalid));
        var ordinary = new ShopDailyActivity.Spec("sku-1", "绿茶", "ORDINARY", start, end, 30, 2, tiers, null, 1, 0);
        assertNull(ordinary.customerNewDays());
        assertNull(ordinary.customerMaxCompletedOrders());
    }

    private static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }
}
