package groupbuy.ops.cases.activity.campaign;

import groupbuy.ops.domain.activity.campaign.adapter.repository.ICampaignRepository;
import groupbuy.ops.domain.activity.campaign.adapter.port.ShopCampaignCorePort;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ShopCampaignEnrollmentRepository;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ShopCampaignEnrollmentLifecycleTest {
    private final Instant now = Instant.parse("2027-01-08T02:00:00Z");
    private final Campaign campaign = new Campaign(1, "mall", new Draft("大促", null, now.minusSeconds(3600),
            now.minusSeconds(20), now.minusSeconds(10), now.plusSeconds(3600), null), CampaignStatus.PUBLISHED);
    private final ICampaignRepository campaigns = mock(ICampaignRepository.class);
    private final ShopCampaignEnrollmentRepository repository = mock(ShopCampaignEnrollmentRepository.class);
    private final ShopSkuPort catalog = mock(ShopSkuPort.class);
    private final ShopCampaignCorePort core = mock(ShopCampaignCorePort.class);
    private final ShopCampaignEnrollmentLifecycle service = new ShopCampaignEnrollmentLifecycle(campaigns, repository,
            catalog, core, Clock.fixed(now, ZoneOffset.UTC));

    @Test
    void batchKeepsApprovedPriceAndRetriesOnlySkuMissingFromVerification() {
        Enrollment green = row(1, "green", Status.APPROVED, ReviewStatus.PENDING, true);
        Enrollment red = row(2, "red", Status.APPROVED, ReviewStatus.APPROVED, false);
        prepare(green, red);
        when(catalog.verify("mall", "external", List.of("green", "red"))).thenReturn(new ShopSkuPort.Verification(
                "ACTIVE", List.of(new ShopSkuPort.Sku("green", "茶", null, null, new BigDecimal("120"), "SELLABLE")),
                null, null, null, now.minusSeconds(60)));
        when(core.activate(eq(campaign), any())).thenReturn("9500");

        service.advance();

        var activated = ArgumentCaptor.forClass(Enrollment.class);
        verify(core).activate(eq(campaign), activated.capture());
        assertEquals(new BigDecimal("79"), activated.getValue().approved().offer().tiers().get(0).memberPrice());
        assertEquals(ReviewStatus.TIMEOUT, activated.getValue().reviewStatus());
        verify(repository).replace(argThat(row -> row.id() == 1), argThat(row ->
                row.status() == Status.ACTIVE && "9500".equals(row.activityId())));
        verify(repository).replace(argThat(row -> row.id() == 2), argThat(row ->
                row.status() == Status.WAITING_VERIFICATION && row.nextAttemptAt().equals(now.plusSeconds(15))));
    }

    @Test
    void lateRestorationDoesNotOpenEvenWhenTheStoreIsCurrentlyActive() {
        Enrollment green = row(1, "green", Status.APPROVED, ReviewStatus.APPROVED, false);
        prepare(green);
        when(catalog.verify(eq("mall"), eq("external"), anyList())).thenReturn(new ShopSkuPort.Verification(
                "ACTIVE", List.of(), null, null, null, now));

        service.advance();

        verify(core, never()).activate(any(), any());
        verify(core).stop(argThat(row -> row.id() == 1));
        verify(repository).replace(any(), argThat(row -> row.status() == Status.NOT_EFFECTIVE));
    }

    @Test
    void pendingFirstReviewExpiresAndExistingCoreActivityIsReconciledBeforeEligibilityCheck() {
        var pending = row(1, "pending", Status.PENDING, ReviewStatus.PENDING, true);
        var published = row(2, "live", Status.WAITING_VERIFICATION, ReviewStatus.APPROVED, false);
        prepare(pending, published);
        when(core.find(argThat(row -> row != null && row.id() == 2))).thenReturn(Optional.of("42"));

        service.advance();

        verify(repository).replace(eq(pending), argThat(row -> row.status() == Status.AUDIT_TIMEOUT));
        verify(repository).replace(argThat(row -> row.id() == 2), argThat(row -> row.status() == Status.ACTIVE));
        verifyNoInteractions(catalog);
        verify(core, never()).activate(any(), any());
    }

    private void prepare(Enrollment... rows) {
        when(repository.due(eq(now), anyInt())).thenReturn(List.of(rows));
        when(repository.replace(any(), any())).thenReturn(true);
        when(campaigns.find("mall", 1, false)).thenReturn(campaign);
        when(core.find(any())).thenReturn(Optional.empty());
    }

    private Enrollment row(long id, String skuId, Status status, ReviewStatus review, boolean pending) {
        var saved = new PriceSnapshot(new EnrollmentInput(skuId, "ORDINARY", 60,
                List.of(new PriceTier(3, new BigDecimal("79"), null, "N", new BigDecimal("79"), null)), null),
                new BigDecimal("100"), "茶", now.minusSeconds(100));
        var revised = new PriceSnapshot(new EnrollmentInput(skuId, "ORDINARY", 60,
                List.of(new PriceTier(3, new BigDecimal("85"), null, "N", new BigDecimal("85"), null)), null),
                new BigDecimal("100"), "茶", now.minusSeconds(90));
        return new Enrollment(id, 1, "mall", "store", "external", "青禾", skuId, "茶",
                campaign.draft().startAt(), campaign.draft().endAt(), 1, status, review,
                status == Status.PENDING ? null : saved, pending ? revised : null, null, null, "pub-" + id,
                null, now, now.minusSeconds(100), campaign.draft().name());
    }
}
