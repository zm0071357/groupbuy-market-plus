package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.adapter.port.ActivitySkuVerificationPort;
import groupbuy.market.plus.domain.activity.adapter.repository.ActivityAdminRepository;
import groupbuy.market.plus.domain.activity.adapter.repository.ShopDailyActivityRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.service.admin.ActivityAdminService;
import groupbuy.market.plus.domain.activity.service.admin.ShopDailyActivityService;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
import groupbuy.market.plus.trigger.http.ShopDailyActivityController;
import org.junit.After;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证店铺日常活动内网接口的鉴权、请求格式和重试口径。 */
public class ShopDailyActivityHttpUnitTest {
    private static final String TOKEN = "test-only-shop-daily-admin-credential";
    private static final String DAILY_ID = "36d8b109-7ae1-4174-92f9-4cf20a1015d0";
    private static final String BASE = "/internal/ops/v1/shop-daily/" + DAILY_ID;
    private static final String CAMPAIGN_BASE = "/internal/ops/v1/shop-campaign/" + DAILY_ID;
    private static final String CAMPAIGN_KEY = "campaign:" + DAILY_ID;
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "shop-1");
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private ShopDailyActivityRepository repository;

    @Before
    public void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        repository = context.getBean(ShopDailyActivityRepository.class);
    }

    @After
    public void closeContext() {
        context.close();
    }

    @Test
    public void requiresAdminCredentialBeforeLookingUpDailyActivity() throws Exception {
        mvc.perform(get(BASE).param("mallId", "mall-a").param("merchantId", "shop-1"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E0043"));
        verifyNoInteractions(repository);
    }

    @Test
    public void platformCanStopDirectPublishedActivityOnlyWithCoreAdminCredential() throws Exception {
        var direct = context.getBean(ActivityAdminRepository.class);
        when(direct.offline(OWNER, 71L)).thenReturn(true);
        String path = "/internal/ops/v1/direct-mall-activities/71/end";
        String body = """
                {"mallId":"mall-a","merchantId":"shop-1"}
                """;
        mvc.perform(post(path).contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(direct);
        mvc.perform(post(path).header("Authorization", "Bearer " + TOKEN)
                        .contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
        verify(direct).offline(OWNER, 71L);
    }

    @Test
    public void returnsStringCoreActivityIdForPublishAndLookup() throws Exception {
        long activityId = 9007199254740995L;
        when(repository.publish(eq(DAILY_ID), eq(OWNER), eq("礼盒"), any(), any())).thenReturn(activityId);
        when(repository.findActivityId(DAILY_ID, OWNER)).thenReturn(activityId);
        mvc.perform(put(BASE).header("Authorization", "Bearer " + TOKEN).contentType("application/json").content("""
                {"mallId":"mall-a","merchantId":"shop-1","skuId":"sku-a","goodsName":"礼盒","name":"国风礼盒",
                 "playType":"ORDINARY","originalPrice":100,"startTime":"2026-12-20T00:00:00Z",
                 "endTime":"2099-01-01T00:00:00Z","validMinutes":30,"userLimit":1,
                 "tiers":[{"targetCount":3,"memberPrice":"79.00","leaderPrice":"75.00"}]}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.activityId").value(Long.toString(activityId)));
        mvc.perform(get(BASE).header("Authorization", "Bearer " + TOKEN).param("mallId", "mall-a").param("merchantId", "shop-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.activityId").value(Long.toString(activityId)));
    }

    @Test
    public void acceptsTheActivityCustomerRuleOnBothFixedPriceEndpoints() throws Exception {
        String payload = """
                {"mallId":"mall-a","merchantId":"shop-1","skuId":"sku-a","goodsName":"礼盒","name":"新客礼盒",
                 "playType":"OLD_BRINGS_NEW","customerNewDays":3,"customerMaxCompletedOrders":0,
                 "originalPrice":100,"startTime":"2026-12-20T00:00:00Z","endTime":"2099-01-01T00:00:00Z",
                 "validMinutes":30,"userLimit":1,"tiers":[{"targetCount":3,"memberPrice":79}]}
                """;
        for (String path : new String[]{BASE, CAMPAIGN_BASE}) {
            mvc.perform(put(path).header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(payload))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
        }
        verify(repository).publish(eq(DAILY_ID), eq(OWNER), any(), any(),
                argThat(draft -> new CustomerRuleVO(3, 0).equals(draft.customerRule())));
        verify(repository).publish(eq(CAMPAIGN_KEY), eq(OWNER), any(), any(),
                argThat(draft -> new CustomerRuleVO(3, 0).equals(draft.customerRule())));
    }

    @Test
    public void preservesIndependentVirtualGroupThresholdsOnBothFixedPriceEndpoints() throws Exception {
        String payload = virtualGroupPublication("LADDER", """
                [{"targetCount":3,"memberPrice":79},
                 {"targetCount":5,"memberPrice":69,"minimumRealPaidCount":3}]
                """);
        var mapper = new ObjectMapper();
        for (String path : new String[]{BASE, CAMPAIGN_BASE}) {
            mvc.perform(put(path).header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(payload))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
        }
        for (String key : new String[]{DAILY_ID, CAMPAIGN_KEY}) {
            verify(repository).publish(eq(key), eq(OWNER), any(), any(), argThat(draft -> {
                var tiers = mapper.valueToTree(draft.tiers());
                return !tiers.get(0).hasNonNull("minimumRealPaidCount")
                        && tiers.get(1).path("minimumRealPaidCount").asInt() == 3;
            }));
        }
    }

    @Test
    public void rejectsVirtualThresholdOutsideTheTierAndOnSkipGroup() throws Exception {
        for (String payload : new String[]{
                virtualGroupPublication("ORDINARY", "[{\"targetCount\":3,\"memberPrice\":79,\"minimumRealPaidCount\":1}]"),
                virtualGroupPublication("ORDINARY", "[{\"targetCount\":3,\"memberPrice\":79,\"minimumRealPaidCount\":3}]"),
                virtualGroupPublication("SKIP_GROUP", "[{\"targetCount\":1,\"memberPrice\":79,\"minimumRealPaidCount\":2}]")
        }) {
            mvc.perform(put(CAMPAIGN_BASE).header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(payload))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E0036"));
        }
        verifyNoInteractions(repository);
    }

    private String virtualGroupPublication(String playType, String tiers) {
        return """
                {"mallId":"mall-a","merchantId":"shop-1","skuId":"sku-a","goodsName":"礼盒","name":"国风礼盒",
                 "playType":"%s","originalPrice":100,"startTime":"2026-12-20T00:00:00Z",
                 "endTime":"2099-01-01T00:00:00Z","validMinutes":30,"userLimit":1,"tiers":%s}
                """.formatted(playType, tiers);
    }

    @Test
    public void usesNotFoundStatusForNeverPublishedActivity() throws Exception {
        when(repository.findActivityId(DAILY_ID, OWNER)).thenReturn(null);
        mvc.perform(get(BASE).header("Authorization", "Bearer " + TOKEN).param("mallId", "mall-a").param("merchantId", "shop-1"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E0039"));
        mvc.perform(post(BASE + "/end").header("Authorization", "Bearer " + TOKEN).contentType("application/json").content("""
                {"mallId":"mall-a","merchantId":"shop-1"}
                """)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E0039"));
    }

    @Test
    public void checksSaleConflictUsingStoreSkuAndTimeWindow() throws Exception {
        String startTime = "2026-12-21T09:00:00Z";
        String endTime = "2026-12-21T10:00:00Z";
        when(repository.hasSaleConflict(OWNER, "sku-a", Instant.parse(startTime), Instant.parse(endTime)))
                .thenReturn(true);

        mvc.perform(get("/internal/ops/v1/shop-daily/conflict").header("Authorization", "Bearer " + TOKEN)
                .param("mallId", "mall-a").param("merchantId", "shop-1").param("skuId", "sku-a")
                .param("startTime", startTime).param("endTime", endTime))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.conflict").value(true));
        mvc.perform(get("/internal/ops/v1/shop-campaign/conflict").header("Authorization", "Bearer " + TOKEN)
                .param("mallId", "mall-a").param("merchantId", "shop-1").param("skuId", "sku-a")
                .param("startTime", startTime).param("endTime", endTime))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.conflict").value(true));
    }

    @Test
    public void rejectsConflictCheckWithInvalidWindowBeforeReading() throws Exception {
        mvc.perform(get("/internal/ops/v1/shop-daily/conflict").header("Authorization", "Bearer " + TOKEN)
                        .param("mallId", "mall-a").param("merchantId", "shop-1").param("skuId", "sku-a")
                        .param("startTime", "2026-12-21T11:00:00Z").param("endTime", "2026-12-21T10:00:00Z"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("0002"));
        verifyNoInteractions(repository);
    }

    @Test
    public void protectsCampaignRoutesAndKeepsTheSameExternalIdSeparateFromDaily() throws Exception {
        mvc.perform(get(CAMPAIGN_BASE).param("mallId", "mall-a").param("merchantId", "shop-1"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E0043"));
        verifyNoInteractions(repository);

        when(repository.findActivityId(DAILY_ID, OWNER)).thenReturn(101L);
        when(repository.findActivityId(CAMPAIGN_KEY, OWNER)).thenReturn(201L);
        mvc.perform(get(BASE).header("Authorization", "Bearer " + TOKEN)
                .param("mallId", "mall-a").param("merchantId", "shop-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.activityId").value("101"));
        mvc.perform(get(CAMPAIGN_BASE).header("Authorization", "Bearer " + TOKEN)
                .param("mallId", "mall-a").param("merchantId", "shop-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.activityId").value("201"));
    }

    @Test
    public void publishesApprovedPriceAndAcceptsTheExistingCampaignValidMinutesRange() throws Exception {
        when(repository.publish(eq(CAMPAIGN_KEY), eq(OWNER), eq("礼盒"), eq(new BigDecimal("100.00")),
                argThat(draft -> Integer.valueOf(43200).equals(draft.validMinutes())
                        && new BigDecimal("79.00").equals(draft.tiers().get(0).memberPrice())
                        && new BigDecimal("75.00").equals(draft.tiers().get(0).leaderPrice()))))
                .thenReturn(9007199254740995L);
        String approved = """
                {"mallId":"mall-a","merchantId":"shop-1","skuId":"sku-a","goodsName":"礼盒","name":"国风礼盒",
                 "playType":"ORDINARY","originalPrice":100,"startTime":"2026-12-20T00:00:00Z",
                 "endTime":"2099-01-01T00:00:00Z","validMinutes":43200,"userLimit":1,
                 "tiers":[{"targetCount":3,"memberPrice":"79.00","leaderPrice":"75.00"}]}
                """;

        mvc.perform(put(CAMPAIGN_BASE).header("Authorization", "Bearer " + TOKEN)
                .contentType("application/json").content(approved))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.activityId").value("9007199254740995"));
        mvc.perform(put(BASE).header("Authorization", "Bearer " + TOKEN)
                .contentType("application/json").content(approved))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("0002"));
    }

    @Test
    public void campaignEndKeepsTheUnpublishedBarrierInTheCampaignNamespace() throws Exception {
        mvc.perform(post(CAMPAIGN_BASE + "/end").header("Authorization", "Bearer " + TOKEN)
                .contentType("application/json").content("""
                {"mallId":"mall-a","merchantId":"shop-1"}
                """)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E0039"));
        verify(repository).stopSales(CAMPAIGN_KEY, OWNER);
    }

    @Test
    public void refusesReservedCampaignKeyThroughDailyEndpoint() throws Exception {
        mvc.perform(get("/internal/ops/v1/shop-daily/" + CAMPAIGN_KEY)
                .header("Authorization", "Bearer " + TOKEN).param("mallId", "mall-a").param("merchantId", "shop-1"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("0002"));
        verifyNoInteractions(repository);
    }

    @Configuration
    @EnableWebMvc
    static class Config {
        @Bean
        ActivitySkuVerificationPort activitySkuVerificationPort() {
            return mock(ActivitySkuVerificationPort.class);
        }

        @Bean
        ActivityAdminAuthConfig activityAdminAuthConfig() {
            return new ActivityAdminAuthConfig(TOKEN, new ObjectMapper());
        }

        @Bean
        ShopDailyActivityRepository shopDailyActivityRepository() {
            return mock(ShopDailyActivityRepository.class);
        }

        @Bean
        ActivityAdminRepository directActivities() {
            return mock(ActivityAdminRepository.class);
        }

        @Bean
        ActivityAdminService activityAdminService(ActivityAdminRepository directActivities) {
            var service = new ActivityAdminService();
            ReflectionTestUtils.setField(service, "repository", directActivities);
            return service;
        }

        @Bean
        ShopDailyActivityController shopDailyActivityController(ShopDailyActivityRepository repository, ActivityAdminService activityAdmin) {
            return new ShopDailyActivityController(new ShopDailyActivityService(repository), activityAdmin);
        }
    }
}
