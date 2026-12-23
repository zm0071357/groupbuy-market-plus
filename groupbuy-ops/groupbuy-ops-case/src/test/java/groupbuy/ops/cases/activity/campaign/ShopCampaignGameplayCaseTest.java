package groupbuy.ops.cases.activity.campaign;

import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.activity.campaign.adapter.port.CampaignSkuEnforcementPort;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ICampaignRepository;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ShopCampaignEnrollmentRepository;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopDailyCorePort;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.activity.daily.adapter.repository.ShopDailyRepository;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopMallStatusPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import static groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShopCampaignGameplayCaseTest {
    private static final String MALL_ID = "mall-a";
    private static final String SHOP_ID = "shop-a";
    private static final long CAMPAIGN_ID = 12;
    private static final long ENROLLMENT_ID = 25;
    private static final Instant NOW = Instant.parse("2027-01-01T08:00:00Z");
    private static final MerchantIdentityVO OWNER = new MerchantIdentityVO(11, null, AccountRoleEnum.MALL_DEVELOPER);
    private final ICampaignRepository campaigns = mock(ICampaignRepository.class);
    private final ShopCampaignEnrollmentRepository repository = mock(ShopCampaignEnrollmentRepository.class);
    private final ShopDailyRepository daily = mock(ShopDailyRepository.class);
    private final ShopDailyCorePort core = mock(ShopDailyCorePort.class);
    private final IShopMallStatusPort mallStatus = mock(IShopMallStatusPort.class);
    private final MallGameplayRepository gameplay = mock(MallGameplayRepository.class);
    private final CampaignSkuEnforcementPort enforcement = mock(CampaignSkuEnforcementPort.class);
    private final ShopCampaignEnrollmentCase service = new ShopCampaignEnrollmentCase(campaigns, repository, daily,
            core, mock(ShopSkuPort.class), mallStatus, mock(ShopCampaignEnrollmentLifecycle.class),
            gameplay, enforcement, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void arrangeOpenReview() {
        var campaign = new Campaign(CAMPAIGN_ID, MALL_ID, new Draft("大促", null, NOW.minusSeconds(3600),
                NOW.plusSeconds(900), NOW.plusSeconds(3600), NOW.plusSeconds(7200), null), CampaignStatus.PUBLISHED);
        when(campaigns.find(eq(MALL_ID), eq(CAMPAIGN_ID), anyBoolean())).thenReturn(campaign);
        when(campaigns.access(OWNER.accountId())).thenReturn(List.of(new Access(MALL_ID, true, true, true)));
        when(mallStatus.isEnabled(MALL_ID)).thenReturn(true);
        when(gameplay.withCurrent(eq(MALL_ID), any()))
                .thenAnswer(call -> call.<Function<MallGameplay, ?>>getArgument(1)
                        .apply(MallGameplay.parse(List.of("ORDINARY"))));
        when(daily.withShopLock(eq(MALL_ID), eq(SHOP_ID), any()))
                .thenAnswer(call -> call.<Supplier<?>>getArgument(2).get());
    }

    @Test
    void blocksFirstApprovalUsingRevokedGameplay() {
        configure(enrollment(null));
        var failure = assertThrows(ShopSsoException.class,
                () -> service.review(OWNER, MALL_ID, CAMPAIGN_ID, ENROLLMENT_ID, 2, true, null));
        assertTrue(failure.getMessage().contains("当前商城未开放"));
        verify(repository, never()).replace(any(), any());
    }

    @Test
    void keepsPreviouslyApprovedOfferWhenRevisionUsesRevokedGameplay() {
        var approved = offer("ORDINARY");
        var existing = enrollment(approved);
        configure(existing);

        var failure = assertThrows(ShopSsoException.class,
                () -> service.review(OWNER, MALL_ID, CAMPAIGN_ID, ENROLLMENT_ID, 2, true, null));
        assertTrue(failure.getMessage().contains("当前商城未开放"));
        assertSame(approved, existing.approved());
        verify(repository, never()).replace(any(), any());
    }

    @Test
    void discountRestrictionBlocksApprovalButAllowsRejection() {
        var existing = enrollment(offer("ORDINARY"));
        configure(existing);
        when(gameplay.withCurrent(eq(MALL_ID), any()))
                .thenAnswer(call -> call.<Function<MallGameplay, ?>>getArgument(1)
                        .apply(new MallGameplay(15, 1)));

        var failure = assertThrows(ShopSsoException.class,
                () -> service.review(OWNER, MALL_ID, CAMPAIGN_ID, ENROLLMENT_ID, 2, true, null));
        assertTrue(failure.getMessage().contains("优惠方式"));
        verify(repository, never()).replace(any(), any());

        when(repository.replace(eq(existing), any())).thenReturn(true);
        var rejected = service.review(OWNER, MALL_ID, CAMPAIGN_ID, ENROLLMENT_ID, 2, false, "请调整优惠方式");
        assertEquals(Status.APPROVED, rejected.status());
        assertEquals(ReviewStatus.REJECTED, rejected.reviewStatus());
        assertSame(existing.approved(), rejected.approved());
    }

    @Test
    void platformSkuBanBlocksApprovalThroughTheNewWorkspace() {
        configure(enrollment(null));
        when(enforcement.isCampaignSkuTakenDown(MALL_ID, SHOP_ID, CAMPAIGN_ID, "sku-1")).thenReturn(true);

        var failure = assertThrows(ShopSsoException.class,
                () -> service.review(OWNER, MALL_ID, CAMPAIGN_ID, ENROLLMENT_ID, 2, true, null));
        assertTrue(failure.getMessage().contains("已被平台下架"));
        verify(repository, never()).replace(any(), any());
    }

    private void configure(Enrollment existing) {
        when(repository.find(MALL_ID, null, CAMPAIGN_ID, ENROLLMENT_ID)).thenReturn(Optional.of(existing));
        when(repository.find(MALL_ID, SHOP_ID, CAMPAIGN_ID, ENROLLMENT_ID)).thenReturn(Optional.of(existing));
    }

    private static Enrollment enrollment(PriceSnapshot approved) {
        return new Enrollment(ENROLLMENT_ID, CAMPAIGN_ID, MALL_ID, SHOP_ID, SHOP_ID, "茶铺", "sku-1", "茶",
                NOW.plusSeconds(3600), NOW.plusSeconds(7200), 2, approved == null ? Status.PENDING : Status.APPROVED,
                ReviewStatus.PENDING, approved, offer("LADDER"), null, null, null, null, null, NOW, "大促");
    }

    private static PriceSnapshot offer(String playType) {
        var tier = new PriceTier(2, new BigDecimal("49"), null, "N", new BigDecimal("49"), null);
        return new PriceSnapshot(new EnrollmentInput("sku-1", playType, 30, List.of(tier), null),
                new BigDecimal("60"), "茶", NOW);
    }
}
