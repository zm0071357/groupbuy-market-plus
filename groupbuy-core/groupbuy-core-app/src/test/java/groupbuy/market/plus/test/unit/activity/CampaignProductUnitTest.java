package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.adapter.port.ActivitySkuVerificationPort;
import groupbuy.market.plus.domain.activity.adapter.repository.ActivityAdminRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
import groupbuy.market.plus.domain.activity.service.discount.impl.MJServiceImpl;
import groupbuy.market.plus.domain.activity.service.discount.impl.NServiceImpl;
import groupbuy.market.plus.domain.tag.adapter.repository.TagRepository;
import org.junit.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证运营预览接入与现有活动报价规则的返回契约。 */
public class CampaignProductUnitTest {

    private static final String TOKEN = "test-admin-campaign-authentication-token";
    private static final String BASE = "/admin/group-buy/campaign-products/101";
    private static final String PAYLOAD = """
            {"mallId":"mall-a","merchantId":"store-1","goodsId":"sku-1","name":"平台大促",
             "startTime":"2099-01-01T00:00:00Z","endTime":"2099-01-02T00:00:00Z",
             "targetCount":3,"memberPrice":79,"validMinutes":30}
            """;

    @Test
    public void previewRequiresAdminAndRejectsProductsOutsideMerchantScope() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(WebConfig.class);
            context.refresh();

            ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "store-1");
            ActivityAdminRepository repository = context.getBean(ActivityAdminRepository.class);
            when(repository.campaignMallEnabled(owner)).thenReturn(true);
            when(repository.product(eq(owner), any())).thenReturn(new ActivityAdminRepository.Product(
                    1L, "sku-1", "商品", "open", "default", new BigDecimal("100.00")));
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            mvc.perform(post(BASE + "/preview").contentType("application/json").content(PAYLOAD))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E0043"));
            mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(PAYLOAD))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
            String ladderPayload = PAYLOAD.replace("\"targetCount\":3,\"memberPrice\":79",
                    "\"playType\":\"LADDER\",\"tiers\":[{\"targetCount\":2,\"strategy\":\"N\",\"value\":79},"
                    + "{\"targetCount\":4,\"strategy\":\"MJ\",\"value\":40,\"threshold\":120}]");
            mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(ladderPayload))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("E0036"))
                    .andExpect(jsonPath("$.info").value("第 2 档未达到优惠门槛"));
            when(repository.products(owner, 0, 20)).thenReturn(List.of(new ActivityAdminRepository.Product(
                    1L, "sku-1", "商品", "open", "default", new BigDecimal("100.00"))));
            mvc.perform(get("/admin/group-buy/campaign-products/catalog").header("Authorization", "Bearer " + TOKEN)
                            .param("mallId", "mall-a").param("merchantId", "store-1"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].goodsId").value("sku-1"));
            when(repository.product(eq(owner), any())).thenReturn(new ActivityAdminRepository.Product(
                    1L, "sku-1", "商品", "open", "default", new BigDecimal("100.00"), false));
            mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(ladderPayload))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("E0040"))
                    .andExpect(jsonPath("$.info").value("商品已下架"));
            when(repository.product(eq(owner), any())).thenReturn(new ActivityAdminRepository.Product(
                    1L, "sku-1", "商品", "open", "default", new BigDecimal("100.00")));
            ActivityOwnerVO otherShop = ActivityOwnerVO.merchant("mall-a", "store-2");
            when(repository.campaignMallEnabled(otherShop)).thenReturn(true);
            mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(PAYLOAD.replace("store-1", "store-2")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("E0040"));
            mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(PAYLOAD.replace("79", "120")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("E0036"));
            when(repository.hasCampaignConflict(eq(owner), any())).thenReturn(true);
            mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(PAYLOAD))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("E0042"));
            when(repository.campaignMallEnabled(owner)).thenReturn(false);
            mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(PAYLOAD))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("E0043"));

            when(repository.publishCampaignProduct(eq(101L), eq(owner), any())).thenReturn(800L);
            mvc.perform(put(BASE).header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(PAYLOAD))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.activityId").value(800));
        }
    }

    @Test
    public void legacyCampaignEndpointPassesTheActivityCustomerRuleToPublication() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(WebConfig.class);
            context.refresh();
            ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "store-1");
            ActivityAdminRepository repository = context.getBean(ActivityAdminRepository.class);
            when(repository.publishCampaignOffer(eq(101L), eq(owner), any(), any())).thenReturn(800L);
            String configured = PAYLOAD.replace("\"targetCount\":3,\"memberPrice\":79",
                    "\"playType\":\"OLD_BRINGS_NEW\",\"customerNewDays\":3,\"customerMaxCompletedOrders\":0,"
                    + "\"tiers\":[{\"targetCount\":3,\"strategy\":\"N\",\"value\":79}]");

            MockMvcBuilders.webAppContextSetup(context).build()
                    .perform(put(BASE).header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(configured))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.activityId").value(800));

            verify(repository).publishCampaignOffer(eq(101L), eq(owner), any(),
                    argThat(offer -> new CustomerRuleVO(3, 0).equals(offer.customerRule())));
        }
    }

    @Test
    public void strategyCampaignCarriesVirtualThresholdThroughValidation() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(WebConfig.class);
            context.refresh();
            ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "store-1");
            ActivityAdminRepository repository = context.getBean(ActivityAdminRepository.class);
            when(repository.publishCampaignOffer(eq(101L), eq(owner), any(), any())).thenReturn(800L);
            String configured = PAYLOAD.replace("\"targetCount\":3,\"memberPrice\":79", """
                    "playType":"LADDER","tiers":[
                    {"targetCount":3,"strategy":"N","value":79},
                    {"targetCount":5,"strategy":"N","value":69,"minimumRealPaidCount":3}]
                    """);
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            mvc.perform(put(BASE).header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json").content(configured))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.activityId").value(800));
            verify(repository).publishCampaignOffer(eq(101L), eq(owner), any(), argThat(offer -> {
                var tiers = new ObjectMapper().valueToTree(offer.tiers());
                return !tiers.get(0).hasNonNull("minimumRealPaidCount")
                        && tiers.get(1).path("minimumRealPaidCount").asInt() == 3;
            }));

            mvc.perform(put(BASE).header("Authorization", "Bearer " + TOKEN)
                            .contentType("application/json")
                            .content(configured.replace("\"minimumRealPaidCount\":3", "\"minimumRealPaidCount\":5")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("E0036"));
        }
    }

    @EnableWebMvc
    @TestConfiguration
    @ComponentScan(basePackages = {"groupbuy.market.plus.trigger.http", "groupbuy.market.plus.domain.activity.service.admin"},
            useDefaultFilters = false, includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
            pattern = ".*\\.(CampaignProductAdminController|CampaignProductService|ActivityAdminService|CampaignProductPricing)"))
    static class WebConfig {

        @Bean
        ActivityAdminRepository activityAdminRepository() {
            return mock(ActivityAdminRepository.class);
        }

        @Bean
        TagRepository tagRepository() {
            return mock(TagRepository.class);
        }

        @Bean("MJ")
        MJServiceImpl fullReduction() {
            return new MJServiceImpl();
        }

        @Bean("N")
        NServiceImpl fixedPrice() {
            return new NServiceImpl();
        }

        @Bean
        ActivitySkuVerificationPort activitySkuVerificationPort() {
            return mock(ActivitySkuVerificationPort.class);
        }

        @Bean
        ActivityAdminAuthConfig activityAdminAuthConfig() {
            return new ActivityAdminAuthConfig(TOKEN, new ObjectMapper());
        }
    }
}
