package groupbuy.ops.domain.activity.campaign.service;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.*;
import static org.junit.jupiter.api.Assertions.*;

class ShopCampaignEnrollmentRulesTest {
    private final Instant now = Instant.parse("2027-01-08T02:00:00Z");
    private final Campaign campaign = new Campaign(1, "mall", new Draft("大促", "说明", now.minusSeconds(3600),
            now.plusSeconds(300), now.plusSeconds(600), now.plusSeconds(7200),
            new Rules(List.of(Play.ORDINARY, Play.TIERED), List.of(Strategy.N, Strategy.ZK), 2, 20, 1, 1440)),
            CampaignStatus.PUBLISHED);

    @Test
    void rejectsStandaloneSkipGroupEvenForCampaignsThatPreviouslyAllowedIt() {
        var existing = campaign.draft();
        var draft = new Draft(existing.name(), existing.description(), existing.enrollStart(), existing.enrollEnd(),
                existing.startAt(), existing.endAt(), new Rules(List.of(Play.SKIP_GROUP), List.of(Strategy.N), 1, 5, 1, 60));
        assertThrows(MerchantException.class, () -> CampaignRules.draft(draft));
        var oldCampaign = new Campaign(2, "mall", draft, CampaignStatus.PUBLISHED);
        var price = new BigDecimal("80");
        var input = new EnrollmentInput("tea", "SKIP_GROUP", 30,
                List.of(new PriceTier(1, price, null, "N", price, null)), price);
        assertThrows(ShopSsoException.class, () -> ShopCampaignEnrollmentRules.snapshot(oldCampaign, input,
                "茶", new BigDecimal("100"), null, null, null, now));
        var ordinary = new EnrollmentInput("tea", "ORDINARY", 30, proposal("79").offer().tiers(), price);
        assertThrows(ShopSsoException.class, () -> ShopCampaignEnrollmentRules.snapshot(campaign, ordinary,
                "茶", new BigDecimal("100"), null, null, null, now));
    }

    @Test
    void preservesTheApprovedPriceUntilRevisionApproved() {
        var initial = proposal("79");
        var changed = proposal("85");
        var row = new Enrollment(1, 1, "mall", "shop", "ext", "青禾", "tea", "茶",
                campaign.draft().startAt(), campaign.draft().endAt(), 0, Status.PENDING, ReviewStatus.PENDING,
                null, initial, null, null, null, null, null, now, "大促");
        var approved = row.approve("pub-1", now);
        var pending = approved.propose(changed, now);
        assertEquals(initial, pending.approved());
        assertEquals(changed, pending.pending());
        assertEquals("pub-1", pending.publicationId());
        var rejected = pending.reject("报价需调低");
        assertEquals(initial, rejected.approved());
        assertEquals(Status.APPROVED, rejected.status());
        assertEquals(ReviewStatus.REJECTED, rejected.reviewStatus());
        assertEquals(changed, pending.approve("pub-2", now).approved());
    }

    @Test
    void rejectsUnpermittedStrategyAndNormalizesFixedPrice() {
        var initial = proposal("79");
        assertEquals(new BigDecimal("79.00"), ShopCampaignEnrollmentRules.snapshot(campaign, initial.offer(),
                "茶", new BigDecimal("100"), null, null, null, now).offer().tiers().get(0).memberPrice());
        var restricted = new EnrollmentInput("tea", "ORDINARY", 60,
                List.of(new PriceTier(5, new BigDecimal("80"), null, "MJ", new BigDecimal("10"), new BigDecimal("90"))), null);
        assertThrows(ShopSsoException.class, () -> ShopCampaignEnrollmentRules.snapshot(campaign, restricted,
                "茶", new BigDecimal("100"), null, null, null, now));
    }

    @Test
    void validatesAndSnapshotsVirtualGroupIndependentlyForEachCampaignTier() {
        var existing = campaign.draft();
        var allowed = new Campaign(1, "mall", new Draft(existing.name(), existing.description(),
                existing.enrollStart(), existing.enrollEnd(), existing.startAt(), existing.endAt(),
                new Rules(List.of(Play.TIERED), List.of(Strategy.N), 2, 20, 1, 1440,
                        null, null, null, null, null, true)), CampaignStatus.PUBLISHED);
        var input = new EnrollmentInput("tea", "LADDER", 60, List.of(
                new PriceTier(3, new BigDecimal("85"), null, "N", null, null),
                new PriceTier(5, new BigDecimal("80"), null, "N", null, null, 3)), null);
        var normalized = ShopCampaignEnrollmentRules.snapshot(allowed, input, "茶", new BigDecimal("100"),
                null, null, null, now).offer().tiers();
        assertNull(normalized.get(0).minimumRealPaidCount());
        assertEquals(3, normalized.get(1).minimumRealPaidCount());
        assertThrows(ShopSsoException.class, () -> ShopCampaignEnrollmentRules.snapshot(campaign, input,
                "茶", new BigDecimal("100"), null, null, null, now));
    }

    private PriceSnapshot proposal(String price) {
        var amount = new BigDecimal(price);
        return new PriceSnapshot(new EnrollmentInput("tea", "ORDINARY", 60,
                List.of(new PriceTier(5, amount, null, "N", amount, null)), null),
                new BigDecimal("100"), "茶", now);
    }
}
