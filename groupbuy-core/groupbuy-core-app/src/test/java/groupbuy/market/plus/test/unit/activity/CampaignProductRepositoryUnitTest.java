package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO;
import groupbuy.market.plus.domain.activity.model.valobj.VerifiedActivitySkuVO;
import groupbuy.market.plus.domain.activity.service.admin.CampaignProductPricing;
import groupbuy.market.plus.domain.activity.service.discount.impl.ZKServiceImpl;
import groupbuy.market.plus.infrastructure.adapter.repository.ActivityAdminRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.ActivityAdminDao;
import groupbuy.market.plus.infrastructure.dao.ActivityDao;
import groupbuy.market.plus.infrastructure.dao.po.CampaignProduct;
import groupbuy.market.plus.infrastructure.dao.po.ManagedActivity;
import groupbuy.market.plus.infrastructure.dao.po.Sku;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 校验报名发布重试对活动写入和关闭状态的影响。 */
public class CampaignProductRepositoryUnitTest {
    private static final long SUBMISSION_ID = 101L;
    private static final long ACTIVITY_ID = 800L;
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "store-1");
    private static final ActivityDraftVO DRAFT = new ActivityDraftVO("平台大促", "sku-1", "open", "default",
            Instant.parse("2020-01-01T00:00:00Z"), Instant.parse("2099-01-01T00:00:00Z"), 30, 1,
            List.of(new GroupBuyTierVO(1L, 3, new BigDecimal("79.00"))), false, null, null);

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final ActivityAdminDao adminDao = mock(ActivityAdminDao.class);
    private final ActivityDao activityDao = mock(ActivityDao.class);
    private final ActivityAdminRepositoryImpl repository = new ActivityAdminRepositoryImpl();

    @Before
    public void connectRepositoryToPersistence() {
        ReflectionTestUtils.setField(repository, "objectMapper", mapper);
        ReflectionTestUtils.setField(repository, "adminDao", adminDao);
        ReflectionTestUtils.setField(repository, "activityDao", activityDao);
    }

    @Test
    public void canReplayCommittedPublicationAfterMallOrProductChanges() throws Exception {
        CampaignProduct publication = new CampaignProduct();
        publication.setActivityId(ACTIVITY_ID);
        publication.setMallId("mall-a");
        publication.setMerchantId("store-1");

        ManagedActivity row = new ManagedActivity();
        row.setId(ACTIVITY_ID);
        row.setActivityId(ACTIVITY_ID);
        row.setState("PUBLISHED");
        row.setDraftJson(mapper.writeValueAsString(DRAFT));

        when(adminDao.findCampaignProductForUpdate(SUBMISSION_ID)).thenReturn(publication);
        when(adminDao.find(OWNER, ACTIVITY_ID, false)).thenReturn(row);

        assertEquals(ACTIVITY_ID, repository.publishCampaignProduct(SUBMISSION_ID, OWNER, DRAFT));
        assertEquals("E0041", assertThrows(AppException.class, () -> repository.publishCampaignProduct(
                SUBMISSION_ID, ActivityOwnerVO.merchant("mall-b", "store-1"), DRAFT)).getCode());
        verify(activityDao, never()).insertManaged(any());
    }

    @Test
    public void cancellationBeforeFirstPublishPreventsLateActivation() {
        CampaignProduct publication = new CampaignProduct();
        when(adminDao.findCampaignProductForUpdate(SUBMISSION_ID)).thenReturn(publication);
        when(adminDao.cancelCampaignProduct(SUBMISSION_ID)).thenAnswer(invocation -> {
            publication.setOffline(true);
            return 1;
        });

        repository.offlineCampaignProduct(SUBMISSION_ID);
        repository.offlineCampaignProduct(SUBMISSION_ID);
        assertEquals("E0041", assertThrows(AppException.class,
                () -> repository.publishCampaignProduct(SUBMISSION_ID, OWNER, DRAFT)).getCode());

        verify(adminDao, times(1)).cancelCampaignProduct(SUBMISSION_ID);
        verify(activityDao, never()).insertManaged(any());
    }

    @Test
    public void existingMerchantOfflineCannotChangeCampaignPublication() {
        ManagedActivity row = new ManagedActivity();
        row.setId(ACTIVITY_ID);
        row.setActivityId(ACTIVITY_ID);
        row.setState("PUBLISHED");
        when(adminDao.find(OWNER, ACTIVITY_ID, true)).thenReturn(row);
        when(adminDao.isCampaignActivity(ACTIVITY_ID)).thenReturn(true);
        when(adminDao.stopManagedOpening(OWNER, ACTIVITY_ID)).thenReturn(1);
        when(adminDao.changeState(OWNER, row)).thenReturn(1);

        assertEquals("E0041", assertThrows(AppException.class, () -> repository.offline(OWNER, ACTIVITY_ID)).getCode());
        verify(adminDao, never()).stopManagedOpening(OWNER, ACTIVITY_ID);
    }

    @Test
    public void campaignOfferUsesActualPriceAndReplaysAfterNameOrOriginalPriceChanges() {
        CampaignProductPricing pricing = new CampaignProductPricing();
        ReflectionTestUtils.setField(pricing, "disCountServiceMap", Map.of("ZK", new ZKServiceImpl()));
        ReflectionTestUtils.setField(repository, "campaignPricing", pricing);
        var offer = pricing.normalize(new CampaignProductOfferVO(CampaignProductOfferVO.PlayType.LADDER, List.of(
                new CampaignProductOfferVO.Tier(2, "ZK", new BigDecimal("0.90"), null),
                new CampaignProductOfferVO.Tier(4, "ZK", new BigDecimal("0.80"), null))));
        CampaignProduct publication = new CampaignProduct();
        ManagedActivity draftRow = new ManagedActivity();
        when(adminDao.findCampaignProductForUpdate(SUBMISSION_ID)).thenReturn(publication);
        when(adminDao.campaignMallEnabled("mall-a", true)).thenReturn(true);
        when(adminDao.product(OWNER, "sku-1", "open", "default", true)).thenReturn(Sku.builder()
                .goodsId("internal-01").source("open").channel("default").originalPrice(new BigDecimal("90.00")).build());
        when(adminDao.create(eq(OWNER), any())).thenAnswer(invocation -> {
            ManagedActivity row = invocation.getArgument(1);
            row.setId(ACTIVITY_ID);
            draftRow.setId(ACTIVITY_ID);
            draftRow.setState("DRAFT");
            draftRow.setDraftJson(row.getDraftJson());
            return 1;
        });
        when(adminDao.find(OWNER, ACTIVITY_ID, true)).thenReturn(draftRow);
        when(activityDao.insertManaged(any())).thenReturn(1);
        when(adminDao.findMappedActivity(eq(OWNER), any())).thenReturn(null);
        when(adminDao.insertMapping(eq(OWNER), any())).thenReturn(1);
        when(adminDao.changeState(eq(OWNER), any())).thenReturn(1);
        when(adminDao.recordCampaignOfferPublication(eq(SUBMISSION_ID), eq(OWNER), eq(ACTIVITY_ID), any()))
                .thenAnswer(invocation -> {
                    publication.setMallId(OWNER.getMallId());
                    publication.setMerchantId(OWNER.getMerchantId());
                    publication.setActivityId(ACTIVITY_ID);
                    publication.setCampaignRequest(invocation.getArgument(3));
                    return 1;
                });

        assertEquals(ACTIVITY_ID, repository.publishCampaignOffer(SUBMISSION_ID, OWNER, DRAFT, offer));
        ActivityDraftVO renamed = new ActivityDraftVO("新活动名", DRAFT.goodsId(), DRAFT.source(), DRAFT.channel(),
                DRAFT.startTime(), DRAFT.endTime(), DRAFT.validMinutes(), DRAFT.userLimit(), List.of(), false, null, null);
        assertEquals(ACTIVITY_ID, repository.publishCampaignOffer(SUBMISSION_ID, OWNER, renamed, offer));

        verify(adminDao).product(OWNER, "sku-1", "open", "default", true);
        verify(adminDao).insertMapping(eq(OWNER), argThat(mapping ->
                new BigDecimal("90.00").equals(mapping.getCampaignOriginalPrice())
                        && mapping.getTiersJson().contains("81.00") && mapping.getTiersJson().contains("72.00")));
    }

    @Test
    public void directMallPublicationStoresVerifiedPriceEvenIfDirectoryPriceDiffers() throws Exception {
        when(adminDao.lockMallActivityPlayMask("mall-a")).thenReturn(1);
        ManagedActivity row = new ManagedActivity();
        row.setId(ACTIVITY_ID);
        row.setState("DRAFT");
        row.setDraftJson(mapper.writeValueAsString(DRAFT));
        when(adminDao.find(OWNER, ACTIVITY_ID, true)).thenReturn(row);
        Sku sku = Sku.builder().goodsId("internal-01").source("open").channel("default")
                .originalPrice(new BigDecimal("50.00")).enabled(true).build();
        when(adminDao.product(OWNER, "sku-1", "open", "default", false)).thenReturn(sku);
        when(adminDao.product(OWNER, "sku-1", "open", "default", true)).thenReturn(sku);
        when(activityDao.insertManaged(any())).thenReturn(1);
        when(adminDao.findMappedActivity(eq(OWNER), any())).thenReturn(null);
        when(adminDao.insertMapping(eq(OWNER), any())).thenReturn(1);
        when(adminDao.changeState(eq(OWNER), any())).thenReturn(1);

        assertEquals(ACTIVITY_ID, repository.publish(OWNER, ACTIVITY_ID, DRAFT,
                new VerifiedActivitySkuVO("已复核商品", new BigDecimal("110.00"))));
        verify(adminDao).insertMapping(eq(OWNER), argThat(mapping ->
                new BigDecimal("110.00").equals(mapping.getCampaignOriginalPrice())));
        verify(adminDao, never()).updateScopedProduct(eq(OWNER), any());
    }

    @Test
    public void firstOrdinaryCampaignPublicationAlsoSnapshotsItsPrice() throws Exception {
        when(adminDao.findCampaignProductForUpdate(SUBMISSION_ID)).thenReturn(new CampaignProduct());
        when(adminDao.campaignMallEnabled("mall-a", true)).thenReturn(true);
        ManagedActivity row = new ManagedActivity();
        row.setId(ACTIVITY_ID);
        row.setState("DRAFT");
        row.setDraftJson(mapper.writeValueAsString(DRAFT));
        when(adminDao.create(eq(OWNER), any())).thenAnswer(invocation -> {
            invocation.<ManagedActivity>getArgument(1).setId(ACTIVITY_ID);
            return 1;
        });
        when(adminDao.find(OWNER, ACTIVITY_ID, true)).thenReturn(row);
        when(adminDao.product(OWNER, "sku-1", "open", "default", true))
                .thenReturn(Sku.builder().goodsId("internal-01").originalPrice(new BigDecimal("100.00")).build());
        when(activityDao.insertManaged(any())).thenReturn(1);
        when(adminDao.findMappedActivity(eq(OWNER), any())).thenReturn(null);
        when(adminDao.insertMapping(eq(OWNER), any())).thenReturn(1);
        when(adminDao.changeState(eq(OWNER), any())).thenReturn(1);
        when(adminDao.recordCampaignPublication(SUBMISSION_ID, OWNER, ACTIVITY_ID)).thenReturn(1);

        assertEquals(ACTIVITY_ID, repository.publishCampaignProduct(SUBMISSION_ID, OWNER, DRAFT));
        verify(adminDao).insertMapping(eq(OWNER), argThat(mapping ->
                new BigDecimal("100.00").equals(mapping.getCampaignOriginalPrice())));
    }

    @Test
    public void firstPublicationRechecksLockedOriginalPrice() throws Exception {
        when(adminDao.findCampaignProductForUpdate(SUBMISSION_ID)).thenReturn(new CampaignProduct());
        when(adminDao.campaignMallEnabled("mall-a", true)).thenReturn(true);
        ManagedActivity row = new ManagedActivity();
        row.setId(ACTIVITY_ID);
        row.setState("DRAFT");
        row.setDraftJson(mapper.writeValueAsString(DRAFT));
        when(adminDao.create(eq(OWNER), any())).thenAnswer(invocation -> {
            invocation.<ManagedActivity>getArgument(1).setId(ACTIVITY_ID);
            return 1;
        });
        when(adminDao.find(OWNER, ACTIVITY_ID, true)).thenReturn(row);
        when(adminDao.product(OWNER, "sku-1", "open", "default", true))
                .thenReturn(Sku.builder().goodsId("internal-01").originalPrice(new BigDecimal("70.00")).build());

        assertEquals("E0036", assertThrows(AppException.class,
                () -> repository.publishCampaignProduct(SUBMISSION_ID, OWNER, DRAFT)).getCode());
        verify(activityDao, never()).insertManaged(any());
        verify(adminDao, never()).recordCampaignPublication(SUBMISSION_ID, OWNER, ACTIVITY_ID);
    }
}
