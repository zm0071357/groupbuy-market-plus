package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.adapter.repository.ActivityAdminRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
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

    @EnableWebMvc
    @TestConfiguration
    @ComponentScan(basePackages = {"groupbuy.market.plus.trigger.http", "groupbuy.market.plus.domain.activity.service.admin"},
            useDefaultFilters = false, includeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
            pattern = ".*\\.(CampaignProductAdminController|CampaignProductService|ActivityAdminService)"))
    static class WebConfig {

        @Bean
        ActivityAdminRepository activityAdminRepository() {
            return mock(ActivityAdminRepository.class);
        }

        @Bean
        ActivityAdminAuthConfig activityAdminAuthConfig() {
            return new ActivityAdminAuthConfig(TOKEN, new ObjectMapper());
        }
    }
}
