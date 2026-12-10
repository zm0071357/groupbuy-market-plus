package groupbuy.market.plus.test.unit.mall;

import groupbuy.market.plus.domain.mall.service.ShopOnboardingRelayService;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingRelayResultVO;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.trigger.http.ShopOnboardingController;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 校验商城开放侧透传的可信来源与参数边界。 */
public class ShopOnboardingHttpUnitTest {

    private static final String BASE = "/open/v1/group-buy/shop-onboarding/applications";
    private final ShopOnboardingRelayService relay = mock(ShopOnboardingRelayService.class);
    private MockMvc mvc;

    @Before
    public void setup() {
        ShopOnboardingController controller = new ShopOnboardingController();
        ReflectionTestUtils.setField(controller, "relay", relay);
        mvc = MockMvcBuilders.standaloneSetup(controller).addInterceptors(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                ReflectionTestUtils.setField(controller, "servletResponse", response);
                return true;
            }
        }).build();
    }

    @Test
    public void forwardsAuthenticatedMallAndIntakeKey() throws Exception {
        when(relay.submit(eq("trusted-mall"), eq("original-key"), argThat(details ->
                details.externalShopId().equals("shop-01") && details.email().equals("owner@example.com"))))
                .thenReturn(new ShopOnboardingRelayResultVO(200, "0000", "成功", null));

        mvc.perform(post(BASE).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "trusted-mall")
                        .header("Idempotency-Key", "original-key").contentType("application/json")
                        .content("{\"externalShopId\":\"shop-01\",\"shopName\":\"书店\",\"phone\":\"12345\",\"email\":\"Owner@example.com\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    public void invalidExternalShopIdDoesNotReachOps() throws Exception {
        mvc.perform(post(BASE).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "trusted-mall")
                        .header("Idempotency-Key", "original-key").contentType("application/json")
                        .content("{\"externalShopId\":\"/foreign\",\"shopName\":\"书店\",\"phone\":\"12345\",\"email\":\"owner@example.com\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("0002"));
        verifyNoInteractions(relay);
    }
}
