package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.catalog.InternalActivitySkuApi;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.trigger.http.exception.ShopSsoExceptionAdvice;
import groupbuy.ops.trigger.http.security.ShopIntakeServiceInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InternalActivitySkuControllerTest {
    private static final String TOKEN = "internal-test-only-service-credential";
    private static final String SHOP = "青禾/一店";
    private static final String SKU = "TEA-001";
    private final ShopSkuPort catalog = mock(ShopSkuPort.class);
    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new InternalActivitySkuController(catalog))
                    .addInterceptors(new ShopIntakeServiceInterceptor(TOKEN))
                    .setControllerAdvice(new ShopSsoExceptionAdvice()).build();

    @Test
    void rejectsRequestsWithoutAnInternalCredential() throws Exception {
        mvc.perform(get(InternalActivitySkuApi.BASE).header("X-Mall-Id", "mall-a")
                        .param("merchantId", SHOP).param("skuId", SKU))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(catalog);
    }

    @Test
    void usesAuthenticatedMallAndReturnsVerifiedCatalogPrice() throws Exception {
        when(catalog.verify("mall-a", SHOP, List.of(SKU))).thenReturn(verification("SELLABLE"));
        mvc.perform(request().param("mallId", "mall-b"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.skuId").value(SKU))
                .andExpect(jsonPath("$.data.originalPrice").value(105.25));
    }

    @Test
    void keepsRetryableCatalogFailuresDistinctFromOffShelfItems() throws Exception {
        when(catalog.verify("mall-a", SHOP, List.of(SKU)))
                .thenReturn(verification("OFF_SHELF"), verification("RETRY"));
        mvc.perform(request())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(request()).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SHOP_SKU_SERVICE_UNAVAILABLE"));
    }

    private MockHttpServletRequestBuilder request() {
        return get(InternalActivitySkuApi.BASE).header("X-Mall-Id", "mall-a")
                .header("Authorization", "Bearer " + TOKEN).param("merchantId", SHOP).param("skuId", SKU);
    }

    private ShopSkuPort.Verification verification(String status) {
        boolean sellable = "SELLABLE".equals(status);
        var sku = new ShopSkuPort.Sku(SKU, sellable ? "绿茶" : null, null, null,
                sellable ? new BigDecimal("105.25") : null, status);
        return new ShopSkuPort.Verification("ACTIVE", List.of(sku), null, null, null, Instant.EPOCH);
    }
}
