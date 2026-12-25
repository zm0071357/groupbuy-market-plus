package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.cases.mall.integration.MallBearerPolicyCase;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Member;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallBearerPolicyRepository;
import groupbuy.ops.trigger.http.exception.MerchantExceptionAdvice;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.CACHE_CONTROL;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MallBearerPolicyControllerTest {
    private static final String MALL = "mall-a";
    private static final String PATH = "/merchant/api/v1/developer-malls/{mallId}/bearer-policy";
    private static final String SESSION = "Bearer test-session";
    private final IDeveloperMallRepository malls = mock(IDeveloperMallRepository.class);
    private final MallBearerPolicyRepository policies = mock(MallBearerPolicyRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = mock(IMerchantAuthCaseService.class);
        when(auth.current("test-session")).thenReturn(new MerchantIdentityVO(12, "dev@example.test", AccountRoleEnum.MALL_DEVELOPER));
        when(malls.findMember(MALL, 12)).thenReturn(Optional.of(new Member(4, 12, "开发者", false, Set.of(CONFIGURATION))));
        when(malls.withLockedMall(eq(MALL), any())).thenAnswer(call ->
                call.<Function<Mall, Object>>getArgument(1).apply(new Mall(MALL, "商城", 1)));
        var mallService = new DeveloperMallService();
        ReflectionTestUtils.setField(mallService, "malls", malls);
        var session = new MerchantSessionInterceptor();
        ReflectionTestUtils.setField(session, "auth", auth);
        var controller = new MallBearerPolicyController(new MallBearerPolicyCase(mallService, malls, policies));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new MerchantExceptionAdvice())
                .addInterceptors(session).build();
    }

    @Test
    void defaultsToPerEndpointAndShowsOnlyGlobalFlag() throws Exception {
        mvc.perform(get(PATH, MALL).header(AUTHORIZATION, SESSION))
                .andExpect(status().isOk())
                .andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.globalEnabled").value(false));
    }

    @Test
    void rejectsGlobalEnableWhenConfiguredEndpointsLackCredentials() throws Exception {
        when(policies.findConfiguredEndpointsWithoutCredential(MALL)).thenReturn(List.of("SKU 搜索", "用户资格查询"));
        mvc.perform(put(PATH, MALL).header(AUTHORIZATION, SESSION).contentType(APPLICATION_JSON)
                        .content("{\"globalEnabled\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.info", containsString("SKU 搜索")))
                .andExpect(jsonPath("$.info", containsString("用户资格查询")));
        verify(policies, never()).saveGlobalEnabled(MALL, true);
    }

    @Test
    void savesGlobalStateAndDoesNotInspectCredentialsWhenDisabling() throws Exception {
        mvc.perform(put(PATH, MALL).header(AUTHORIZATION, SESSION).contentType(APPLICATION_JSON)
                        .content("{\"globalEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.globalEnabled").value(false));
        verify(policies, never()).findConfiguredEndpointsWithoutCredential(MALL);
        verify(policies).saveGlobalEnabled(MALL, false);
        mvc.perform(put(PATH, MALL).header(AUTHORIZATION, SESSION).contentType(APPLICATION_JSON)
                        .content("{\"globalEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.globalEnabled").value(true));
        verify(policies).saveGlobalEnabled(MALL, true);
    }

    @Test
    void rejectsAnonymousAndUnauthorizedMallRequests() throws Exception {
        mvc.perform(get(PATH, MALL)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH, "mall-b").header(AUTHORIZATION, SESSION)).andExpect(status().isForbidden());
    }
}
