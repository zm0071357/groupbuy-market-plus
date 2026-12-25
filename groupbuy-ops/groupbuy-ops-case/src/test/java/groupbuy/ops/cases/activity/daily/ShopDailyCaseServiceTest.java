package groupbuy.ops.cases.activity.daily;

import groupbuy.ops.domain.activity.campaign.adapter.port.CampaignSkuReservationPort;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopDailyCorePort;
import groupbuy.ops.domain.activity.daily.adapter.repository.ShopDailyRepository;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.domain.shop.access.model.valobj.ShopSsoGrant;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.domain.mall.catalog.adapter.port.AudienceTagValidationPort;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import static groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity.Status.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ShopDailyCaseServiceTest {
    private final Instant now = Instant.parse("2027-01-01T10:00:10Z");
    private final Instant start = now.minusSeconds(10);
    private final ShopDailyRepository repo = mock(ShopDailyRepository.class);
    private final ShopSkuPort sku = mock(ShopSkuPort.class);
    private final ShopDailyCorePort core = mock(ShopDailyCorePort.class);
    private final CampaignSkuReservationPort reservations = mock(CampaignSkuReservationPort.class);
    private final MallGameplayRepository gameplay = mock(MallGameplayRepository.class);
    private final AudienceTagValidationPort audienceTags = mock(AudienceTagValidationPort.class);
    private final ShopDailyCaseService service = new ShopDailyCaseService(repo, sku, core, reservations, gameplay, audienceTags,
            Clock.fixed(now, ZoneOffset.UTC));

    @BeforeEach
    void enablePlayTypes() {
        when(gameplay.withCurrent(eq("mall"), any()))
                .thenAnswer(call -> call.<Function<MallGameplay, ?>>getArgument(1).apply(MallGameplay.ALL));
    }

    @Test
    void revokedPlayCannotCreateDraftEvenWhenMallCatalogAllowsIt() {
        when(gameplay.withCurrent(eq("mall"), any())).thenAnswer(call ->
                call.<Function<MallGameplay, ?>>getArgument(1).apply(MallGameplay.parse(List.of("LADDER"))));
        when(sku.verify(eq("mall"), eq("merchant"), anyList())).thenReturn(verified(now));
        var manager = new ShopWorkspaceSession(new ShopSsoGrant("mall", "id", "login", "merchant",
                new ShopAuthorization("ALLOWED", "MANAGE", "a", "ACTIVE", "b", "shop")), "mall", "shop");
        var failure = assertThrows(groupbuy.ops.domain.shop.access.exception.ShopSsoException.class,
                () -> service.create(manager, row(DRAFT, now.plusSeconds(120)).spec()));

        assertTrue(failure.getMessage().contains("当前商城未开放"));
        verify(repo, never()).insert(any());
    }

    @Test
    void rejectsAnUnavailableAudienceTagBeforeScheduling() {
        var activity = row(DRAFT, now.plusSeconds(120), List.of("gold-member", "new-member"), "ALL");
        when(repo.withShopLock(eq("mall"), eq("merchant"), any()))
                .thenAnswer(call -> call.<Supplier<?>>getArgument(2).get());
        when(repo.find("mall", "merchant", activity.id())).thenReturn(Optional.of(activity));
        when(sku.verify(eq("mall"), eq("merchant"), anyList())).thenReturn(verified(now));
        var manager = new ShopWorkspaceSession(new ShopSsoGrant("mall", "id", "login", "merchant",
                new ShopAuthorization("ALLOWED", "MANAGE", "a", "ACTIVE", "b", "shop")), "mall", "shop");
        doThrow(new groupbuy.ops.types.exception.MerchantException(groupbuy.ops.types.enums.MerchantErrorCodeEnum.INVALID_PARAMETER,
                "标签未开放给店铺")).when(audienceTags).validate("mall", List.of("gold-member", "new-member"), true, true);

        var failure = assertThrows(groupbuy.ops.domain.shop.access.exception.ShopSsoException.class,
                () -> service.publish(manager, activity.id(), activity.version()));

        assertEquals("标签未开放给店铺", failure.getMessage());
        verify(audienceTags).validate("mall", List.of("gold-member", "new-member"), true, true);
        verify(repo, never()).replace(any(), any());
    }

    @Test
    void shopEditorReadsOnlyItsMallEffectiveRules() {
        var manager = new ShopWorkspaceSession(new ShopSsoGrant("mall", "id", "login", "merchant",
                new ShopAuthorization("ALLOWED", "MANAGE", "a", "ACTIVE", "b", "shop")), "mall", "shop");
        when(gameplay.effective("mall")).thenReturn(new MallGameplay(1, 4));

        var policy = service.activityPolicy(manager);

        assertEquals(List.of("ORDINARY"), policy.playTypes());
        assertEquals(List.of("ZK"), policy.discountStrategies());
        verify(gameplay).effective("mall");
    }

    @Test
    void lateRestoreMustNotPublish() {
        var activity = row(SCHEDULED, start);
        when(repo.replace(any(), any())).thenReturn(true);
        when(core.find(any())).thenReturn(Optional.empty());
        when(sku.verify(eq("mall"), eq("merchant"), anyList())).thenReturn(verified(now));
        service.advance(activity);
        var changes = ArgumentCaptor.forClass(ShopDailyActivity.class);
        verify(repo, times(2)).replace(any(), changes.capture());
        assertEquals(RESCHEDULE_REQUIRED, changes.getValue().status());
        verify(core, never()).open(any());
    }

    @Test
    void latestCatalogPriceDoesNotReplaceSavedPrice() {
        var activity = row(SCHEDULED, start);
        when(repo.replace(any(), any())).thenReturn(true);
        when(core.find(any())).thenReturn(Optional.empty());
        when(sku.verify(eq("mall"), eq("merchant"), anyList())).thenReturn(verified(start.minusSeconds(1)));
        when(core.open(any())).thenReturn("9001");
        service.advance(activity);
        var activated = ArgumentCaptor.forClass(ShopDailyActivity.class);
        verify(core).open(activated.capture());
        assertEquals(new BigDecimal("100"), activated.getValue().originalPrice());
        assertEquals(new BigDecimal("79"), activated.getValue().spec().tiers().get(0).memberPrice());
    }

    @Test
    void conflictingScheduleKeepsEntirePreviousConfiguration() {
        assertConflictingEdit(false);
    }

    @Test
    void approvedCampaignKeepsItsSlotAgainstADailyScheduleEdit() {
        assertConflictingEdit(true);
    }

    private void assertConflictingEdit(boolean campaignReserved) {
        var activity = row(SCHEDULED, now.plusSeconds(120));
        when(repo.withShopLock(eq("mall"), eq("merchant"), any())).thenAnswer(call -> call.<Supplier<?>>getArgument(2).get());
        when(repo.find("mall", "merchant", activity.id())).thenReturn(Optional.of(activity));
        if (campaignReserved) {
            when(reservations.hasReservation("mall", "merchant", activity.spec().skuId(),
                    activity.spec().startTime(), activity.spec().endTime())).thenReturn(true);
        } else {
            when(repo.overlaps(any())).thenReturn(true);
        }
        when(sku.verify(eq("mall"), eq("merchant"), anyList())).thenReturn(verified(now.minusSeconds(30)));
        var manager = new ShopWorkspaceSession(new ShopSsoGrant("mall", "id", "login", "merchant",
                new ShopAuthorization("ALLOWED", "MANAGE", "a", "ACTIVE", "b", "shop")), "mall", "shop");
        assertThrows(groupbuy.ops.domain.shop.access.exception.ShopSsoException.class,
                () -> service.edit(manager, activity.id(), activity.version(), activity.spec()));
        verify(repo, never()).replace(any(), any());
    }

    private ShopDailyActivity row(ShopDailyActivity.Status status, Instant opening) {
        return row(status, opening, List.of(), "ANY");
    }

    private ShopDailyActivity row(ShopDailyActivity.Status status, Instant opening, List<String> tagIds, String mode) {
        var spec = new ShopDailyActivity.Spec("sku-1", "茶", "ORDINARY", opening, opening.plusSeconds(3600), 30, 2,
                List.of(new ShopDailyActivity.Tier(3, new BigDecimal("79"), null)), null, null, null, null, tagIds, mode);
        return new ShopDailyActivity("id", "mall", "merchant", "merchant", 1, status, spec, "茶",
                new BigDecimal("100"), "publication", null, null, start);
    }

    private static ShopSkuPort.Verification verified(Instant changed) {
        var item = new ShopSkuPort.Sku("sku-1", "茶", "双罐", null, new BigDecimal("120"), "SELLABLE");
        return new ShopSkuPort.Verification("ACTIVE", List.of(item), null, null, null, changed);
    }
}
