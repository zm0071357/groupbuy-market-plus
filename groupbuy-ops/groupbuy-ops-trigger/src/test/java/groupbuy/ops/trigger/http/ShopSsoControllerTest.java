package groupbuy.ops.trigger.http;

import groupbuy.ops.api.shop.access.ShopSsoApi;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.domain.shop.access.model.valobj.ShopSsoGrant;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.trigger.http.exception.ShopSsoExceptionAdvice;
import groupbuy.ops.trigger.http.security.ShopIntakeServiceInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ShopSsoControllerTest {
    private static final String INTAKE = "test-core-relay-only-abcdefghijklmn";
    private static final String LAUNCH = "l".repeat(43);
    private static final String WORKSPACE = "w".repeat(43);
    private static final String REQUEST = """
            {"operatorId":"employee","mallSessionId":"login-a","externalShopId":"shop-a"}
            """;

    private final ShopSsoCaseService service = mock(ShopSsoCaseService.class);
    private final MallOperationsSsoCaseService operations = mock(MallOperationsSsoCaseService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
                    new ShopSsoController(service, operations, "https://work.example.test/workspace/shop", ""))
            .setControllerAdvice(new ShopSsoExceptionAdvice())
            .addMappedInterceptors(new String[]{ShopSsoApi.INTERNAL_LAUNCH}, new ShopIntakeServiceInterceptor(INTAKE))
            .build();

    @Test
    void internalLaunchRequiresIndependentCoreCredential() throws Exception {
        mvc.perform(post(ShopSsoApi.INTERNAL_LAUNCH).header("X-Mall-Id", "mall-a")
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void internalLaunchReturnsOneTimeCodeInFragmentWithNoStore() throws Exception {
        when(service.launch("mall-a", "employee", "login-a", "shop-a")).thenReturn(LAUNCH);

        mvc.perform(post(ShopSsoApi.INTERNAL_LAUNCH).header("X-Mall-Id", "mall-a")
                        .header("Authorization", "Bearer " + INTAKE)
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.launchUrl").value("https://work.example.test/workspace/shop#launchCode=" + LAUNCH))
                .andExpect(jsonPath("$.data.expiresInSeconds").value(60));
    }

    @Test
    void exchangeDoesNotRequireCoreCredentialAndReturnsOnlyEffectivePermission() throws Exception {
        var current = new ShopAuthorization("ALLOWED", "MANAGE", "p1", "SUSPENDED", "s2", "青禾");
        var grant = new ShopSsoGrant("mall-a", "employee", "login-a", "shop-a", current);
        var session = new ShopWorkspaceSession(grant, "商城 A", "青禾");
        when(service.exchange(LAUNCH)).thenReturn(new ShopSsoCaseService.Exchange(WORKSPACE, session));

        mvc.perform(post(ShopSsoApi.WORKSPACE_EXCHANGE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"launchCode\":\"" + LAUNCH + "\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.workspaceToken").value(WORKSPACE))
                .andExpect(jsonPath("$.data.shopEligibility").value("SUSPENDED"))
                .andExpect(jsonPath("$.data.permission").value("VIEW"))
                .andExpect(jsonPath("$.data.merchantId").value("shop-a"))
                .andExpect(jsonPath("$.data.externalShopId").doesNotExist())
                .andExpect(jsonPath("$.data.idleTimeoutSeconds").value(1800));
    }

    @Test
    void operationsScopeLaunchesInSeparateWorkspaceAndDoesNotInvokeShopSso() throws Exception {
        when(operations.launch("mall-a", "employee", "login-a")).thenReturn(LAUNCH);
        mvc.perform(post(ShopSsoApi.INTERNAL_LAUNCH).header("X-Mall-Id", "mall-a")
                        .header("Authorization", "Bearer " + INTAKE)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                         {"operatorId":"employee","mallSessionId":"login-a","scope":"MALL_OPERATIONS"}
                                         """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.launchUrl").value("https://work.example.test/workspace/mall#launchCode=" + LAUNCH));
        verifyNoInteractions(service);
    }

    @Test
    void operationsLaunchRejectsAnExplicitShopIdentifier() throws Exception {
        mvc.perform(post(ShopSsoApi.INTERNAL_LAUNCH).header("X-Mall-Id", "mall-a")
                        .header("Authorization", "Bearer " + INTAKE)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                         {"operatorId":"employee","mallSessionId":"login-a","externalShopId":"shop-a","scope":"MALL_OPERATIONS"}
                                         """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SHOP_SSO_INVALID_REQUEST"));
        verifyNoInteractions(service, operations);
    }

    @Test
    void operationsExchangeReturnsOnlyMallMetadata() throws Exception {
        var grant = new MallOperationsSession.Grant("mall-a", "employee", "login-a", "version-1");
        when(operations.exchange(LAUNCH)).thenReturn(new MallOperationsSsoCaseService.Exchange(
                WORKSPACE, new MallOperationsSession(grant, "商城 A")));
        mvc.perform(post(ShopSsoApi.OPERATIONS_EXCHANGE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"launchCode\":\"" + LAUNCH + "\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.workspaceToken").value(WORKSPACE))
                .andExpect(jsonPath("$.data.mallId").value("mall-a"))
                .andExpect(jsonPath("$.data.mallName").value("商城 A"))
                .andExpect(jsonPath("$.data.merchantId").doesNotExist())
                .andExpect(jsonPath("$.data.idleTimeoutSeconds").value(1800));
        verifyNoInteractions(service);
    }

    @Test
    void malformedExchangeGetsProtocolInvalidRequest() throws Exception {
        mvc.perform(post(ShopSsoApi.WORKSPACE_EXCHANGE).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SHOP_SSO_INVALID_REQUEST"));
        verifyNoInteractions(service);
    }
}
