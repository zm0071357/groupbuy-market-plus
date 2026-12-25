package groupbuy.ops.cases.activity.enforcement;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.activity.campaign.adapter.port.ICampaignCorePort;
import groupbuy.ops.domain.activity.campaign.adapter.port.ShopCampaignCorePort;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ICampaignRepository;
import groupbuy.ops.domain.activity.campaign.adapter.repository.ShopCampaignEnrollmentRepository;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Enrollment;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.ReviewStatus;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Status;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopDailyCorePort;
import groupbuy.ops.domain.activity.daily.adapter.repository.ShopDailyRepository;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.enforcement.adapter.repository.ActivityEnforcementRepository;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.*;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.PERMISSION;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ActivityEnforcementCaseTest {
    private static final Instant NOW = Instant.parse("2027-01-01T10:00:10Z");
    private static final String ID = "c27b0265-a8f9-42e4-b6ce-a6021aabb628";
    private static final Key DAILY_KEY = new Key(Type.DAILY, ID, null, "mall", "shop");
    private static final Key CAMPAIGN_KEY = new Key(Type.CAMPAIGN_SKU, "74", 20L, "mall", "shop");
    private final ActivityEnforcementRepository repository = mock(ActivityEnforcementRepository.class);
    private final ShopDailyRepository daily = mock(ShopDailyRepository.class);
    private final ShopCampaignEnrollmentRepository campaign = mock(ShopCampaignEnrollmentRepository.class);
    private final ShopDailyCorePort dailyCore = mock(ShopDailyCorePort.class);
    private final ShopCampaignCorePort campaignCore = mock(ShopCampaignCorePort.class);
    private final ICampaignRepository legacyCampaign = mock(ICampaignRepository.class);
    private final ICampaignCorePort legacyCore = mock(ICampaignCorePort.class);
    private final ActivityEnforcementCaseService service = new ActivityEnforcementCaseService(
            repository, daily, campaign, dailyCore, campaignCore, legacyCampaign, legacyCore, Clock.fixed(NOW, ZoneOffset.UTC));
    private final SessionIdentityVO operator = new SessionIdentityVO(17, "operator", "运营", 1,
            Set.of(RoleCodeEnum.OPERATOR), List.of(new PermissionGrantVO(
            PERMISSION, null, "活动监管", PermissionKindEnum.MENU, 100)));

    @BeforeEach
    void authorizeFixtureMall() {
        when(repository.mallBelongsToPlatform(OpsPlatformEnum.EXTERNAL, "mall")).thenReturn(true);
    }

    @Test
    void crossPlatformTakedownDoesNotBeginAWrite() {
        var internal = operator.forPlatform(OpsPlatformEnum.INTERNAL);
        assertEquals(OpsErrorCodeEnum.NOT_FOUND,
                assertThrows(OpsException.class, () -> service.takedown(internal, DAILY_KEY, "虚假宣传")).getError());
        verify(repository, never()).register(any());
        verifyNoInteractions(daily, campaign, dailyCore, campaignCore);
    }

    @Test
    void scheduledDailyWritesTerminalIntentBeforeContactingCore() {
        var spec = new ShopDailyActivity.Spec("sku", "活动", "ORDINARY", NOW.plusSeconds(60),
                NOW.plusSeconds(3600), 30, 1, List.of(), null);
        var row = new ShopDailyActivity(ID, "mall", "shop", "shop", 3, ShopDailyActivity.Status.SCHEDULED,
                spec, "商品", null, "publication", null, null, spec.startTime());
        var ending = row.move(ShopDailyActivity.Status.ENDING, null, "平台违规下架", null);
        when(daily.withShopLock(eq("mall"), eq("shop"), any())).thenAnswer(call -> call.<Supplier<?>>getArgument(2).get());
        when(daily.findForUpdate("mall", "shop", ID)).thenReturn(Optional.of(row));
        when(daily.find("mall", "shop", ID)).thenReturn(Optional.of(ending));
        when(daily.replace(any(), any())).thenReturn(true);
        when(repository.claim(any(), any(), any())).thenReturn(true);
        when(repository.view(DAILY_KEY)).thenReturn(Optional.of(view(DAILY_KEY)));
        service.takedown(operator, DAILY_KEY, "虚假宣传");
        var ordered = inOrder(daily, repository, dailyCore);
        ordered.verify(daily).replace(row, ending);
        ordered.verify(repository).register(new Takedown(DAILY_KEY, null, 17, "虚假宣传", NOW, null));
        ordered.verify(repository).claim(eq(DAILY_KEY), eq(NOW), any());
        ordered.verify(dailyCore).end(ending, true);
        ordered.verify(repository).complete(eq(DAILY_KEY), eq(17L), eq(NOW));
    }

    @Test
    void approvedSkuClosesBothChannelsAndCancelsPendingRevision() {
        var row = new Enrollment(74, 20, "mall", "shop", "shop", "店", "sku", "大促 SKU",
                NOW.plusSeconds(45), NOW.plusSeconds(3600), 8, Status.APPROVED, ReviewStatus.PENDING,
                null, null, null, null, "publication", null, NOW.plusSeconds(45), NOW, "大促");
        var ending = row.beginPlatformTakedown("平台违规下架");
        assertEquals(ReviewStatus.REJECTED, ending.reviewStatus());
        assertEquals("平台违规下架", ending.reviewReason());
        when(repository.withDecision(any())).thenAnswer(call -> call.<Supplier<?>>getArgument(0).get());
        when(legacyCampaign.find("mall", 20, true)).thenReturn(publishedCampaign());
        when(campaign.findForUpdate("mall", "shop", 20, 74)).thenReturn(Optional.of(row));
        when(campaign.find("mall", "shop", 20, 74)).thenReturn(Optional.of(ending));
        when(campaign.replace(any(), any())).thenReturn(true);
        var legacyKey = new Key(Type.CAMPAIGN_SKU, "legacy-78", 20L, "mall", "shop");
        var legacyOffer = new CampaignModels.Offer("sku", CampaignModels.Play.ORDINARY, 30, List.of());
        var legacy = new CampaignModels.Submission(78, 20, "mall", 5, "shop", legacyOffer,
                CampaignModels.SubmissionStatus.ACTIVE, null, 125L, false);
        var legacyEnding = new CampaignModels.Submission(78, 20, "mall", 5, "shop", legacyOffer,
                CampaignModels.SubmissionStatus.OFFLINE, "平台违规下架", 125L, true);
        when(legacyCampaign.findScopedSkuForUpdate("mall", "shop", 20, "sku")).thenReturn(legacy);
        when(legacyCampaign.findSubmission("mall", 20, 78, false)).thenReturn(legacyEnding);
        when(legacyCampaign.transition(any(), eq(CampaignModels.SubmissionStatus.OFFLINE), any(),
                eq(125L), anyBoolean(), any())).thenReturn(true);
        when(repository.claim(any(), any(), any())).thenReturn(true);
        when(repository.view(CAMPAIGN_KEY)).thenReturn(Optional.of(view(CAMPAIGN_KEY)));
        service.takedown(operator, CAMPAIGN_KEY, "虚假宣传");
        verify(campaign).replace(row, ending);
        verify(campaignCore).stop(ending, true);
        verify(legacyCore).offline(78, true);
        verify(repository).register(new Takedown(CAMPAIGN_KEY, "sku", 17, "虚假宣传", NOW, null));
        verify(repository).register(new Takedown(legacyKey, "sku", 17, "虚假宣传", NOW, null));
    }

    @Test
    void directMallActivityIsStoppedByExactCoreScope() {
        var key = new Key(Type.DAILY, "direct-74", null, "mall", "shop");
        when(repository.withDecision(any())).thenAnswer(call -> call.<Supplier<?>>getArgument(0).get());
        when(repository.lockDirectActivity(key, NOW)).thenReturn(true);
        when(repository.claim(any(), any(), any())).thenReturn(true);
        when(repository.view(key)).thenReturn(Optional.of(view(key)));
        service.takedown(operator, key, "虚假宣传");
        var ordered = inOrder(repository, dailyCore);
        ordered.verify(repository).lockDirectActivity(key, NOW);
        ordered.verify(repository).register(new Takedown(key, null, 17, "虚假宣传", NOW, null));
        ordered.verify(dailyCore).endDirect("mall", "shop", 74, true);
        ordered.verify(repository).complete(key, 17, NOW);
        verifyNoInteractions(daily);
    }

    @Test
    void uncertainCoreResponseKeepsDecisionAndRetriesTheSameObject() {
        var key = new Key(Type.DAILY, "direct-74", null, "mall", "shop");
        var request = new Takedown(key, null, 17, "虚假宣传", NOW, null);
        when(repository.withDecision(any())).thenAnswer(call -> call.<Supplier<?>>getArgument(0).get());
        when(repository.lockDirectActivity(key, NOW)).thenReturn(true);
        when(repository.claim(any(), any(), any())).thenReturn(true);
        when(repository.view(key)).thenReturn(Optional.of(
                new View(key, "活动", "PROCESSING", "74", "sku", "虚假宣传", 17L, NOW, null)));
        doThrow(new IllegalStateException("未收到核心响应")).doNothing()
                .when(dailyCore).endDirect("mall", "shop", 74, true);

        assertEquals("PROCESSING", service.takedown(operator, key, "虚假宣传").status());
        verify(repository).register(request);
        verify(repository).retry(key, NOW.plusSeconds(60), NOW.plusSeconds(15));
        verify(repository, never()).complete(any(), anyLong(), any());

        when(repository.due(NOW, 20)).thenReturn(List.of(request));
        service.retryPending();
        verify(dailyCore, times(2)).endDirect("mall", "shop", 74, true);
        verify(repository).complete(key, 17, NOW);
    }

    @Test
    void legacyApprovedSkuUsesItsOriginalCoreTakedownBeforeOpening() {
        var key = new Key(Type.CAMPAIGN_SKU, "legacy-74", 20L, "mall", "shop");
        var offer = new CampaignModels.Offer("sku", CampaignModels.Play.ORDINARY, 30, List.of());
        var row = new CampaignModels.Submission(74, 20, "mall", 5, "shop", offer,
                CampaignModels.SubmissionStatus.APPROVED, null, null, false);
        var ending = new CampaignModels.Submission(74, 20, "mall", 5, "shop", null,
                CampaignModels.SubmissionStatus.OFFLINE, "平台违规下架", null, true);
        when(legacyCampaign.find("mall", 20, true)).thenReturn(publishedCampaign());
        when(legacyCampaign.findSubmission("mall", 20, 74, true)).thenReturn(row);
        when(legacyCampaign.findSubmission("mall", 20, 74, false)).thenReturn(ending);
        when(legacyCampaign.transition(any(), eq(CampaignModels.SubmissionStatus.OFFLINE), any(),
                isNull(), anyBoolean(), any())).thenReturn(true);
        when(repository.withDecision(any())).thenAnswer(call -> call.<Supplier<?>>getArgument(0).get());
        when(repository.claim(any(), any(), any())).thenReturn(true);
        when(repository.view(key)).thenReturn(Optional.of(view(key)));
        service.takedown(operator, key, "虚假宣传");
        var ordered = inOrder(legacyCampaign, repository, legacyCore);
        ordered.verify(legacyCampaign).transition(row, CampaignModels.SubmissionStatus.OFFLINE,
                "平台违规下架", null, true, NOW);
        ordered.verify(repository).register(new Takedown(key, "sku", 17, "虚假宣传", NOW, null));
        ordered.verify(legacyCore).offline(74, true);
        ordered.verify(legacyCampaign).transition(ending, CampaignModels.SubmissionStatus.OFFLINE,
                "平台违规下架", null, false, null);
        verifyNoInteractions(daily);
    }

    @Test
    void retryStillAppliesPlatformRuleAfterOrdinaryClosureFinished() {
        var request = new Takedown(DAILY_KEY, null, 17, "虚假宣传", NOW, null);
        var spec = new ShopDailyActivity.Spec("sku", "活动", "ORDINARY", NOW.minusSeconds(60),
                NOW.plusSeconds(3600), 30, 1, List.of(), null);
        var ended = new ShopDailyActivity(ID, "mall", "shop", "shop", 4, ShopDailyActivity.Status.ENDED,
                spec, "商品", null, "publication", "42", null, spec.startTime());
        when(repository.due(NOW, 20)).thenReturn(List.of(request));
        when(repository.claim(any(), any(), any())).thenReturn(true);
        when(daily.find("mall", "shop", ID)).thenReturn(Optional.of(ended));

        service.retryPending();

        var ordered = inOrder(dailyCore, repository);
        ordered.verify(dailyCore).end(ended, true);
        ordered.verify(repository).complete(DAILY_KEY, 17, NOW);
        verify(daily, never()).replace(any(), any());
    }

    @Test
    void existingTakedownReturnsOriginalDecisionWithoutRewritingReason() {
        var prior = new Takedown(DAILY_KEY, null, 17, "最初决定", NOW.minusSeconds(90), NOW.minusSeconds(30));
        when(daily.withShopLock(eq("mall"), eq("shop"), any())).thenAnswer(call -> call.<Supplier<?>>getArgument(2).get());
        when(repository.find(DAILY_KEY)).thenReturn(Optional.of(prior));
        when(repository.view(DAILY_KEY)).thenReturn(Optional.of(view(DAILY_KEY)));
        service.takedown(operator, DAILY_KEY, "重复提交");
        verify(repository, never()).register(any());
        verifyNoInteractions(dailyCore);
    }

    @Test
    void developerCannotTakeDownActivity() {
        var developer = new SessionIdentityVO(18, "developer", "开发", 1, Set.of(RoleCodeEnum.DEVELOPER),
                operator.permissions());
        assertEquals(OpsErrorCodeEnum.FORBIDDEN,
                assertThrows(OpsException.class, () -> service.takedown(developer, DAILY_KEY, "虚假宣传")).getError());
        verifyNoInteractions(repository, daily, campaign);
    }

    private static CampaignModels.Campaign publishedCampaign() {
        var draft = new CampaignModels.Draft("交易大促", "", NOW.minusSeconds(10), NOW.plusSeconds(30),
                NOW.plusSeconds(60), NOW.plusSeconds(3600), null);
        return new CampaignModels.Campaign(20, "mall", draft, CampaignModels.CampaignStatus.PUBLISHED);
    }

    private static View view(Key key) {
        return new View(key, "待开场商品", "TAKEN_DOWN", null, "sku", "虚假宣传", 17L, NOW, NOW);
    }
}
