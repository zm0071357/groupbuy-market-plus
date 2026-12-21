package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.adapter.repository.ShopDailyActivityRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.service.admin.ShopDailyActivityService;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
import groupbuy.market.plus.trigger.http.ShopDailyActivityController;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
    }

    @Test
    public void rejectsConflictCheckWithInvalidWindowBeforeReading() throws Exception {
        mvc.perform(get("/internal/ops/v1/shop-daily/conflict").header("Authorization", "Bearer " + TOKEN)
                        .param("mallId", "mall-a").param("merchantId", "shop-1").param("skuId", "sku-a")
                        .param("startTime", "2026-12-21T11:00:00Z").param("endTime", "2026-12-21T10:00:00Z"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("0002"));
        verifyNoInteractions(repository);
    }

    @Configuration
    @EnableWebMvc
    static class Config {
        @Bean
        ActivityAdminAuthConfig activityAdminAuthConfig() {
            return new ActivityAdminAuthConfig(TOKEN, new ObjectMapper());
        }

        @Bean
        ShopDailyActivityRepository shopDailyActivityRepository() {
            return mock(ShopDailyActivityRepository.class);
        }

        @Bean
        ShopDailyActivityController shopDailyActivityController(ShopDailyActivityRepository repository) {
            return new ShopDailyActivityController(new ShopDailyActivityService(repository));
        }
    }
}
