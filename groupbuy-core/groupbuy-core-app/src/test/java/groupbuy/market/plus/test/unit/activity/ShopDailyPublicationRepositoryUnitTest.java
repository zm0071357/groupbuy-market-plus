package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.infrastructure.adapter.repository.ActivityAdminRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.ActivityAdminDao;
import groupbuy.market.plus.infrastructure.dao.ActivityDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao;
import groupbuy.market.plus.infrastructure.dao.ShopDailyPublicationDao;
import groupbuy.market.plus.infrastructure.dao.po.ManagedActivity;
import groupbuy.market.plus.infrastructure.dao.po.SCSkuActivity;
import groupbuy.market.plus.infrastructure.dao.po.ShopDailyPublication;
import groupbuy.market.plus.infrastructure.dao.po.Sku;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 日常活动首次生效、对账和提前结束复用核心销售及补报规则。 */
public class ShopDailyPublicationRepositoryUnitTest {
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "shop-1");
    private static final String DAILY_ID = "36d8b109-7ae1-4174-92f9-4cf20a1015d0";
    private static final long ACTIVITY_ID = 500L;
    private static final BigDecimal SNAPSHOT_PRICE = new BigDecimal("100.00");
    private static final ActivityDraftVO DRAFT = new ActivityDraftVO("日常拼团", "AB-001", "open", "default",
            Instant.parse("2025-01-01T00:00:00Z"), Instant.parse("2099-01-01T00:00:00Z"), 30, 1,
            List.of(new GroupBuyTierVO(1L, 3, new BigDecimal("79.00"), new BigDecimal("75.00"))), false, null, null);

    private final ActivityAdminDao activityAdminDao = mock(ActivityAdminDao.class);
    private final ActivityDao activityDao = mock(ActivityDao.class);
    private final GroupBuyTeamDao teams = mock(GroupBuyTeamDao.class);
    private final ShopDailyPublicationDao publications = mock(ShopDailyPublicationDao.class);
    private final ActivityAdminRepositoryImpl repository = new ActivityAdminRepositoryImpl();
    private final ShopDailyPublication publication = new ShopDailyPublication();

    @Before
    public void setup() {
        ReflectionTestUtils.setField(repository, "objectMapper", new ObjectMapper().findAndRegisterModules());
        ReflectionTestUtils.setField(repository, "adminDao", activityAdminDao);
        ReflectionTestUtils.setField(repository, "activityDao", activityDao);
        ReflectionTestUtils.setField(repository, "groupBuyTeamDao", teams);
        ReflectionTestUtils.setField(repository, "shopDailyDao", publications);
        when(publications.lock(OWNER, DAILY_ID)).thenReturn(publication);
        when(publications.stop(OWNER, DAILY_ID)).thenAnswer(call -> {
            publication.setStopped(true);
            return 1;
        });
    }

    @Test
    public void activatesAtSavedPricesAndReplaysSameSnapshotWithoutReadingLivePrice() {
        ManagedActivity row = new ManagedActivity();
        when(activityAdminDao.campaignMallEnabled(OWNER.getMallId(), true)).thenReturn(true);
        Sku existing = Sku.builder().goodsId("local-sku").source("open").channel("default")
                .originalPrice(new BigDecimal("60.00")).enabled(true).build();
        when(activityAdminDao.product(OWNER, "AB-001", "open", "default", false)).thenReturn(existing);
        when(activityAdminDao.product(OWNER, "AB-001", "open", "default", true)).thenReturn(existing);
        when(activityAdminDao.create(eq(OWNER), any())).thenAnswer(call -> {
            ManagedActivity draft = call.getArgument(1);
            draft.setId(ACTIVITY_ID);
            row.setId(ACTIVITY_ID);
            row.setState("DRAFT");
            row.setDraftJson(draft.getDraftJson());
            return 1;
        });
        when(activityAdminDao.find(OWNER, ACTIVITY_ID, true)).thenReturn(row);
        when(activityDao.insertManaged(any())).thenReturn(1);
        when(activityAdminDao.findMappedActivity(eq(OWNER), any())).thenReturn(null);
        when(activityAdminDao.insertMapping(eq(OWNER), any())).thenReturn(1);
        when(activityAdminDao.changeState(eq(OWNER), any())).thenReturn(1);
        when(publications.record(eq(OWNER), eq(DAILY_ID), eq(ACTIVITY_ID), any())).thenAnswer(call -> {
            publication.setRequest(call.getArgument(3));
            publication.setActivityId(ACTIVITY_ID);
            return 1;
        });
        when(publications.findActivityId(OWNER, DAILY_ID)).thenReturn(ACTIVITY_ID);

        ActivityDraftVO terms = oldBringsNewDraft(new CustomerRuleVO(3, 0));
        var tagIds = java.util.stream.IntStream.range(0, 100)
                .mapToObj(i -> "membership-audience-tag-" + String.format(java.util.Locale.ROOT, "%03d", i))
                .toList();
        var tier = terms.tiers().get(0);
        var enabledTier = new GroupBuyTierVO(tier.tierId(), tier.targetCount(), tier.memberPrice(), tier.leaderPrice(), 2);
        ActivityDraftVO configuredDraft = new ActivityDraftVO(terms.name(), terms.goodsId(), terms.source(), terms.channel(),
                terms.startTime(), terms.endTime(), terms.validMinutes(), terms.userLimit(), List.of(enabledTier),
                terms.skipGroupEnabled(), terms.skipGroupPrice(), terms.eligibilityShopId(), terms.customerRule(),
                null, tagIds, "ALL");
        assertEquals(ACTIVITY_ID, repository.publish(DAILY_ID, OWNER, "礼盒", SNAPSHOT_PRICE, configuredDraft));
        assertEquals(ACTIVITY_ID, repository.publish(DAILY_ID, OWNER, "礼盒", SNAPSHOT_PRICE, configuredDraft));
        assertEquals(Long.valueOf(ACTIVITY_ID), repository.findActivityId(DAILY_ID, OWNER));
        assertEquals("E0041", assertThrows(AppException.class,
                () -> repository.publish(DAILY_ID, OWNER, "不同商品名", SNAPSHOT_PRICE, DRAFT)).getCode());
        verify(activityAdminDao).product(OWNER, "AB-001", "open", "default", true);
        verify(activityAdminDao).insertMapping(eq(OWNER), argThat((SCSkuActivity mapping) ->
                SNAPSHOT_PRICE.equals(mapping.getCampaignOriginalPrice()) && mapping.getTiersJson().contains("75.00")
                        && mapping.getTiersJson().contains("\"minimumRealPaidCount\":2")
                        && Integer.valueOf(3).equals(mapping.getCustomerNewDays())
                        && Integer.valueOf(0).equals(mapping.getCustomerMaxCompletedOrders())));
        verify(activityDao).insertManaged(argThat(activity -> activity.getRequiredAudienceTagId() == null
                && String.join(",", tagIds).equals(activity.getRequiredAudienceTagIds())
                && "ALL".equals(activity.getAudienceTagMatchMode())));
        assertEquals("E0041", assertThrows(AppException.class,
                () -> repository.publish(DAILY_ID, OWNER, "礼盒", SNAPSHOT_PRICE, terms)).getCode());
    }

    @Test
    public void replaysPreUpgradePublicationButRejectsChangingThePublishedThreshold() throws Exception {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        var stored = mapper.createObjectNode();
        stored.put("goodsName", "礼盒");
        stored.put("originalPrice", SNAPSHOT_PRICE);
        ObjectNode previousDraft = (ObjectNode) mapper.readTree(mapper.writeValueAsString(oldBringsNewDraft(null)));
        previousDraft.remove("customerRule");
        previousDraft.remove("requiredAudienceTagId");
        previousDraft.remove("requiredAudienceTagIds");
        previousDraft.remove("audienceTagMatchMode");
        stored.set("draft", previousDraft);
        publication.setRequest(mapper.writeValueAsString(stored));
        publication.setActivityId(ACTIVITY_ID);

        assertEquals(ACTIVITY_ID, repository.publish(DAILY_ID, OWNER, "礼盒", SNAPSHOT_PRICE,
                oldBringsNewDraft(CustomerRuleVO.DEFAULT)));
        assertEquals("E0041", assertThrows(AppException.class, () -> repository.publish(DAILY_ID, OWNER, "礼盒",
                SNAPSHOT_PRICE, oldBringsNewDraft(new CustomerRuleVO(3, 0)))).getCode());

        publication.setRequest(mapper.writeValueAsString(
                new PublicationSnapshot("礼盒", SNAPSHOT_PRICE, oldBringsNewDraft(new CustomerRuleVO(3, 0)))));
        assertEquals(ACTIVITY_ID, repository.publish(DAILY_ID, OWNER, "礼盒", SNAPSHOT_PRICE,
                oldBringsNewDraft(new CustomerRuleVO(3, 0))));
        assertEquals("E0041", assertThrows(AppException.class, () -> repository.publish(DAILY_ID, OWNER, "礼盒",
                SNAPSHOT_PRICE, oldBringsNewDraft(CustomerRuleVO.DEFAULT))).getCode());
    }

    @Test
    public void replaysHistoricalSingletonAndRejectsSwitchingTheAudienceAfterPublication() throws Exception {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        var previous = (ObjectNode) mapper.valueToTree(new PublicationSnapshot("礼盒", SNAPSHOT_PRICE, DRAFT));
        var previousDraft = (ObjectNode) previous.path("draft");
        previousDraft.put("requiredAudienceTagId", "vip");
        previousDraft.remove("requiredAudienceTagIds");
        previousDraft.remove("audienceTagMatchMode");
        publication.setRequest(mapper.writeValueAsString(previous));
        publication.setActivityId(ACTIVITY_ID);

        var sameDraft = previousDraft.deepCopy();
        sameDraft.remove("requiredAudienceTagId");
        sameDraft.putArray("requiredAudienceTagIds").add("vip");
        sameDraft.put("audienceTagMatchMode", "ANY");
        assertEquals(ACTIVITY_ID, repository.publish(DAILY_ID, OWNER, "礼盒", SNAPSHOT_PRICE,
                mapper.treeToValue(sameDraft, ActivityDraftVO.class)));

        sameDraft.putArray("requiredAudienceTagIds").add("vip").add("gold");
        sameDraft.put("audienceTagMatchMode", "ALL");
        var changed = mapper.treeToValue(sameDraft, ActivityDraftVO.class);
        assertEquals("E0041", assertThrows(AppException.class,
                () -> repository.publish(DAILY_ID, OWNER, "礼盒", SNAPSHOT_PRICE, changed)).getCode());
    }

    private record PublicationSnapshot(String goodsName, BigDecimal originalPrice, ActivityDraftVO draft) {}

    private ActivityDraftVO oldBringsNewDraft(CustomerRuleVO rule) {
        return new ActivityDraftVO(DRAFT.name(), DRAFT.goodsId(), DRAFT.source(), DRAFT.channel(), DRAFT.startTime(),
                DRAFT.endTime(), DRAFT.validMinutes(), DRAFT.userLimit(), DRAFT.tiers(), false, null, "shop-1", rule);
    }

    @Test
    public void stoppingPublishedShopDailyIsIdempotentAndClosesExistingTeamSales() {
        publication.setActivityId(ACTIVITY_ID);
        ManagedActivity row = new ManagedActivity();
        row.setId(ACTIVITY_ID);
        row.setActivityId(ACTIVITY_ID);
        row.setState("PUBLISHED");
        when(activityAdminDao.find(OWNER, ACTIVITY_ID, true)).thenReturn(row);
        when(activityAdminDao.stopManagedOpening(OWNER, ACTIVITY_ID)).thenReturn(1);
        when(activityAdminDao.changeState(OWNER, row)).thenReturn(1);

        assertTrue(repository.stopSales(DAILY_ID, OWNER));
        assertTrue(repository.stopSales(DAILY_ID, OWNER));
        verify(teams).stopActivityTeamSales(OWNER, ACTIVITY_ID);
        verify(activityAdminDao).stopManagedOpening(OWNER, ACTIVITY_ID);
        verify(publications, times(1)).stop(OWNER, DAILY_ID);
    }

    @Test
    public void unknownStopDoesNotExposeActivityAndRejectsLateActivation() {
        assertFalse(repository.stopSales(DAILY_ID, OWNER));
        assertEquals("E0041", assertThrows(AppException.class,
                () -> repository.publish(DAILY_ID, OWNER, "礼盒", SNAPSHOT_PRICE, DRAFT)).getCode());
    }
}
