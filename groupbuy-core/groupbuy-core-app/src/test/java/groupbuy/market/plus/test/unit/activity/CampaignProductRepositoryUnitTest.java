package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
