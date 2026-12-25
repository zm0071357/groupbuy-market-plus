package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.cases.mall.integration.MallCustomerProfileConfigurationCase;
import groupbuy.ops.cases.mall.integration.MallBearerPolicyCase;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Member;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerProfileConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerProfileConfigurationRepository.View;
import groupbuy.ops.trigger.http.exception.MerchantExceptionAdvice;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.CACHE_CONTROL;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MallCustomerProfileConfigurationControllerTest {
    private static final String MALL = "mall-a";
    private static final String URL = "https://mall.example.test/customer-profile";
    private static final String TOKEN = "test-only-qualification-query-credential";
    private static final String PATH = "/merchant/api/v1/developer-malls/{mallId}/customer-profile-service";
    private final IMerchantAuthCaseService auth = mock(IMerchantAuthCaseService.class);
    private final IDeveloperMallRepository malls = mock(IDeveloperMallRepository.class);
    private final MallCustomerProfileConfigurationRepository configuration = mock(MallCustomerProfileConfigurationRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(auth.current("test-session")).thenReturn(new MerchantIdentityVO(12, "dev@example.test",
                AccountRoleEnum.MALL_DEVELOPER));
        when(malls.findMember(MALL, 12)).thenReturn(Optional.of(new Member(4, 12, "开发者", false, Set.of(CONFIGURATION))));
        when(malls.withLockedMall(anyString(), any())).thenAnswer(call ->
                call.<Function<Mall, Object>>getArgument(1).apply(new Mall(call.getArgument(0), "商城", 1)));
        var mallService = new DeveloperMallService();
        ReflectionTestUtils.setField(mallService, "malls", malls);
        var session = new MerchantSessionInterceptor();
        ReflectionTestUtils.setField(session, "auth", auth);
        var controller = new MallCustomerProfileConfigurationController(
                new MallCustomerProfileConfigurationCase(mallService, malls, configuration, mock(MallBearerPolicyCase.class)));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new MerchantExceptionAdvice())
                .addInterceptors(session).build();
    }

    @Test
    void savesConfigurationForAuthorizedMallAndReturnsOnlyPublicFields() throws Exception {
        mvc.perform(authenticated(get(PATH, MALL)))
                .andExpect(status().isOk()).andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.credentialConfigured").value(false));

        mvc.perform(payload(MALL, URL, TOKEN))
                .andExpect(status().isOk()).andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.profileUrl").value(URL))
                .andExpect(jsonPath("$.data.credentialConfigured").value(true))
                .andExpect(jsonPath("$.data.credential").doesNotExist());
        verify(configuration).save(MALL, URL, TOKEN, false, false);
    }

    @Test
    void rejectsUnauthenticatedOrUnauthorizedMallOperations() throws Exception {
        mvc.perform(get(PATH, MALL)).andExpect(status().isUnauthorized());
        mvc.perform(authenticated(get(PATH, "mall-b"))).andExpect(status().isForbidden());
        mvc.perform(payload("mall-b", URL, TOKEN)).andExpect(status().isForbidden());
        when(malls.findMember(MALL, 12)).thenReturn(Optional.of(new Member(4, 12, "开发者", false, Set.of())));
        mvc.perform(payload(MALL, URL, TOKEN)).andExpect(status().isForbidden());
        verifyNoInteractions(configuration);
    }

    @Test
    void acceptsFirstConfigurationWithoutBearerCredentialByDefault() throws Exception {
        mvc.perform(payload(MALL, URL, null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.credentialConfigured").value(false))
                .andExpect(jsonPath("$.data.bearerEnabled").value(false));
    }

    private MockHttpServletRequestBuilder payload(String mallId, String url, String credential) {
        String body = credential == null ? "{\"profileUrl\":\"%s\"}".formatted(url)
                : "{\"profileUrl\":\"%s\",\"credential\":\"%s\"}".formatted(url, credential);
        return authenticated(put(PATH, mallId)).contentType(APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer test-session");
    }
}
