package groupbuy.market.plus.test.unit.activity;

import groupbuy.market.plus.domain.activity.adapter.repository.ShopDailyActivityRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopDailyOfferVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopDailyOfferVO.Tier;
import groupbuy.market.plus.domain.activity.service.admin.ShopDailyActivityService;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 店铺日常活动使用已保存的 SKU 报价，并保留当前核心玩法约束。 */
public class ShopDailyActivityUnitTest {
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "shop-1");
    private final ShopDailyActivityRepository repository = mock(ShopDailyActivityRepository.class);
    private final ShopDailyActivityService service = new ShopDailyActivityService(repository);

    @Test
    public void publishesOneSkuWithFixedTierPricesAndNoAutomaticLeaderDiscount() {
        ShopDailyOfferVO offer = offer("LADDER", List.of(tier(10, "79", "75"), tier(5, "89", null)), null);
        when(repository.publish(eq("daily-1"), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")), any()))
                .thenAnswer(invocation -> {
                    groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO draft = invocation.getArgument(4);
                    assertEquals("AB-001", draft.goodsId());
                    assertEquals(2, draft.tiers().size());
                    assertEquals(new BigDecimal("89.00"), draft.tiers().get(0).leaderPrice());
                    assertEquals(new BigDecimal("79.00"), draft.tiers().get(1).memberPrice());
                    assertEquals(new BigDecimal("75.00"), draft.tiers().get(1).leaderPrice());
                    return 123L;
                });
        assertEquals(123L, service.publish("daily-1", OWNER, offer));
    }

    @Test
    public void preservesOldBringsNewAndSkipGroupSemantics() {
        service.publish("daily-1", OWNER, offer("OLD_BRINGS_NEW", List.of(tier(3, "69", null)), null));
        service.publish("daily-2", OWNER, offer("SKIP_GROUP", List.of(tier(1, "79", null)), null));
        verify(repository).publish(eq("daily-1"), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")),
                org.mockito.ArgumentMatchers.argThat(draft -> "shop-1".equals(draft.eligibilityShopId())
                        && CustomerRuleVO.DEFAULT.equals(draft.customerRule())));
        verify(repository).publish(eq("daily-2"), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")),
                org.mockito.ArgumentMatchers.argThat(draft -> draft.tiers().isEmpty() && draft.skipGroupEnabled()
                        && new BigDecimal("79.00").equals(draft.skipGroupPrice())));
    }

    @Test
    public void fixedPriceCampaignPublishesItsOwnCustomerRule() {
        ShopDailyOfferVO trend = offer("OLD_BRINGS_NEW", List.of(tier(3, "69", null)), null);
        var configured = new ShopDailyOfferVO(trend.skuId(), trend.goodsName(), trend.originalPrice(),
                trend.name(), trend.playType(), trend.startTime(), trend.endTime(), trend.validMinutes(),
                trend.userLimit(), trend.tiers(), trend.skipGroupPrice(), 3, 0);
        service.publishCampaign("offer-1", OWNER, configured);

        verify(repository).publish(eq("campaign:offer-1"), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")),
                org.mockito.ArgumentMatchers.argThat(draft -> new CustomerRuleVO(3, 0).equals(draft.customerRule())));
    }

    @Test
    public void tagRestrictionAppliesIndependentlyOfOldBringsNew() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        var base = offer("SKIP_GROUP", List.of(tier(1, "79", null)), null);
        com.fasterxml.jackson.databind.node.ObjectNode json = mapper.valueToTree(base);
        json.put("requiredAudienceTagId", "gold-member");
        var configured = mapper.treeToValue(json, ShopDailyOfferVO.class);

        service.publish("daily-1", OWNER, configured);

        verify(repository).publish(eq("daily-1"), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")),
                org.mockito.ArgumentMatchers.argThat(draft ->
                        "gold-member".equals(mapper.valueToTree(draft).path("requiredAudienceTagId").textValue())));
    }

    @Test
    public void publishesAllTagsInStableOrderAndLetsAnEmptyListClearAnOldTag() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        var offer = offer("ORDINARY", List.of(tier(3, "79", null)), null);
        com.fasterxml.jackson.databind.node.ObjectNode json = mapper.valueToTree(offer);
        json.put("requiredAudienceTagId", "legacy");
        json.put("audienceTagMatchMode", "ALL");
        json.putArray("requiredAudienceTagIds").add("vip").add("gold").add("vip");

        service.publish("daily-1", OWNER, mapper.treeToValue(json, ShopDailyOfferVO.class));
        json.putArray("requiredAudienceTagIds");
        service.publish("daily-2", OWNER, mapper.treeToValue(json, ShopDailyOfferVO.class));

        verify(repository).publish(eq("daily-1"), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")),
                org.mockito.ArgumentMatchers.argThat(draft -> {
                    var serialized = mapper.valueToTree(draft);
                    return "[\"gold\",\"vip\"]".equals(serialized.path("requiredAudienceTagIds").toString())
                            && "ALL".equals(serialized.path("audienceTagMatchMode").textValue());
                }));
        verify(repository).publish(eq("daily-2"), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")),
                org.mockito.ArgumentMatchers.argThat(draft -> {
                    var serialized = mapper.valueToTree(draft);
                    return "[]".equals(serialized.path("requiredAudienceTagIds").toString())
                            && "ANY".equals(serialized.path("audienceTagMatchMode").textValue());
                }));
    }

    @Test
    public void publishesLargeAudienceRulesWithoutTruncatingTheSelection() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        var offer = offer("ORDINARY", List.of(tier(3, "79", null)), null);
        com.fasterxml.jackson.databind.node.ObjectNode json = mapper.valueToTree(offer);
        var tags = json.putArray("requiredAudienceTagIds");
        for (int i = 0; i < 100; i++) {
            tags.add("tag-" + i);
        }
        json.put("audienceTagMatchMode", "ALL");
        service.publish("daily-100", OWNER, mapper.treeToValue(json, ShopDailyOfferVO.class));

        verify(repository).publish(eq("daily-100"), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")),
                org.mockito.ArgumentMatchers.argThat(draft -> draft.requiredAudienceTagIds().size() == 100
                        && "ALL".equals(draft.audienceTagMatchMode())));
    }

    @Test
    public void rejectsMalformedAudienceRulesBeforePublication() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        var offer = offer("ORDINARY", List.of(tier(3, "79", null)), null);
        com.fasterxml.jackson.databind.node.ObjectNode json = mapper.valueToTree(offer);
        json.putArray("requiredAudienceTagIds").add((String) null);
        var malformed = mapper.treeToValue(json, ShopDailyOfferVO.class);
        assertThrows(AppException.class, () -> service.publish("daily-1", OWNER, malformed));

        json.putArray("requiredAudienceTagIds").add("gold");
        json.put("audienceTagMatchMode", "UNKNOWN");
        var unknownMode = mapper.treeToValue(json, ShopDailyOfferVO.class);
        assertThrows(AppException.class, () -> service.publish("daily-1", OWNER, unknownMode));
        verifyNoInteractions(repository);
    }

    @Test
    public void rejectsIncompleteCustomerRuleBeforeTouchingStorage() {
        ShopDailyOfferVO trend = offer("OLD_BRINGS_NEW", List.of(tier(3, "69", null)), null);
        var invalid = new ShopDailyOfferVO(trend.skuId(), trend.goodsName(), trend.originalPrice(),
                trend.name(), trend.playType(), trend.startTime(), trend.endTime(), trend.validMinutes(),
                trend.userLimit(), trend.tiers(), trend.skipGroupPrice(), null, 0);

        assertThrows(AppException.class, () -> service.publish("daily-1", OWNER, invalid));
        verifyNoInteractions(repository);
    }

    @Test
    public void rejectsAnInvalidLeaderPriceBeforeTouchingStorage() {
        AppException failure = assertThrows(AppException.class, () ->
                service.publish("daily-1", OWNER, offer("ORDINARY", List.of(tier(5, "79", "80")), null)));
        assertEquals("E0036", failure.getCode());
        verifyNoInteractions(repository);
    }

    private ShopDailyOfferVO offer(String playType, List<Tier> tiers, BigDecimal skipGroupPrice) {
        return new ShopDailyOfferVO("AB-001", "礼盒", new BigDecimal("100"), "每日好物", playType,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2099-01-01T00:00:00Z"), 30, 1, tiers,
                skipGroupPrice);
    }

    private Tier tier(int people, String member, String leader) {
        return new Tier(people, new BigDecimal(member), leader == null ? null : new BigDecimal(leader));
    }
}
