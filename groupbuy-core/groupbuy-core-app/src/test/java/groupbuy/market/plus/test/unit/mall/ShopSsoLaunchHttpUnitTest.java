package groupbuy.market.plus.test.unit.mall;

import groupbuy.market.plus.domain.mall.model.valobj.ShopSsoLaunchVO;
import groupbuy.market.plus.domain.mall.service.ShopSsoLaunchService;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.trigger.http.ShopSsoLaunchController;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 校验跳转入口的可信商城归属与响应语义。 */
public class ShopSsoLaunchHttpUnitTest {

    private static final String PATH = "/open/v1/group-buy/shop-sso/launches";
    private final ShopSsoLaunchService service = mock(ShopSsoLaunchService.class);
    private MockMvc mvc;

    @Before
    public void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ShopSsoLaunchController(service)).build();
    }

    @Test
    public void forwardsTheAuthenticatedMallAndPreservesCreatedResponse() throws Exception {
        var details = new ShopSsoLaunchVO.Request("catalog", "operator", "session");
        var launch = new ShopSsoLaunchVO.Launch("https://workspace.example.com/shop-workspace#launchCode=example", 60);
        when(service.launch("mall-a", details)).thenReturn(new ShopSsoLaunchVO.Result(201, "0000", "成功", launch));

        mvc.perform(post(PATH).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json")
                        .content("{\"mallId\":\"mall-b\",\"externalShopId\":\"catalog\",\"operatorId\":\"operator\",\"mallSessionId\":\"session\"}"))
                .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.expiresInSeconds").value(60));
    }

    @Test
    public void preservesTheBusinessErrorAndHttpStatus() throws Exception {
        var details = new ShopSsoLaunchVO.Request("catalog", "operator", "session");
        when(service.launch("mall-a", details)).thenReturn(new ShopSsoLaunchVO.Result(
                401, "MALL_LOGIN_INVALID", "商城登录已失效", null));

        mvc.perform(post(PATH).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json")
                        .content("{\"externalShopId\":\"catalog\",\"operatorId\":\"operator\",\"mallSessionId\":\"session\"}"))
                .andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("MALL_LOGIN_INVALID"));
    }

    @Test
    public void launchesMallOperationsWithoutAShop() throws Exception {
        var launch = new ShopSsoLaunchVO.Launch("https://workspace.example.com/workspace/mall#launchCode=example", 60);
        when(service.launch(eq("mall-a"), any())).thenReturn(new ShopSsoLaunchVO.Result(201, "0000", "成功", launch));

        mvc.perform(post(PATH).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json")
                        .content("{\"scope\":\"MALL_OPERATIONS\",\"operatorId\":\"operator\",\"mallSessionId\":\"session\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    public void rejectsUnknownScopeAndShopBoundMallScope() throws Exception {
        for (String scope : new String[] {"EVERYTHING", "MALL_OPERATIONS"}) {
            mvc.perform(post(PATH).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                            .contentType("application/json")
                            .content("{\"scope\":\"" + scope + "\",\"externalShopId\":\"catalog\",\"operatorId\":\"operator\",\"mallSessionId\":\"session\"}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test
    public void rejectsMissingFieldsBeforeTheServiceCall() throws Exception {
        mvc.perform(post(PATH).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("{\"externalShopId\":\"catalog\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SHOP_SSO_INVALID_REQUEST"));
        verifyNoInteractions(service);
    }
}
