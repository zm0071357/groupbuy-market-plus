package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.cases.mall.developer.DeveloperMallCredentialCaseService;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.WebhookSecretVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.WebhookStatusVO;
import groupbuy.ops.trigger.http.exception.MerchantExceptionAdvice;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeveloperMallCredentialControllerTest {
    private final DeveloperMallCredentialCaseService credentials = mock(DeveloperMallCredentialCaseService.class);
    private final IMerchantAuthCaseService auth = mock(IMerchantAuthCaseService.class);

    @Test
    void issuesViaAuthenticatedAccountAndDisablesCaching() throws Exception {
        when(auth.current("test-session")).thenReturn(new MerchantIdentityVO(12, "owner@example.test",
                AccountRoleEnum.MALL_DEVELOPER));
        when(credentials.issue(12, "mall-a")).thenReturn(new CredentialVO("mall-a", "test-credential"));

        mvc().perform(post("/merchant/api/v1/developer-malls/mall-a/credential")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer test-session"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.mallId").value("mall-a"))
                .andExpect(jsonPath("$.data.token").value("test-credential"));
    }

    @Test
    void missingSessionCannotIssueCredential() throws Exception {
        mvc().perform(post("/merchant/api/v1/developer-malls/mall-a/credential"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(credentials);
    }

    @Test
    void activateUsesSessionActorAndRejectsMissingOrOutOfRangeRevision() throws Exception {
        when(auth.current("test-session")).thenReturn(new MerchantIdentityVO(12, "owner@example.test",
                AccountRoleEnum.MALL_DEVELOPER));
        var http = mvc();
        String url = "/merchant/api/v1/developer-malls/mall-a/webhook-key/activate";
        for (String body : new String[]{"{}", "{\"revision\":-1}", "{\"revision\":2147483647}"}) {
            http.perform(post(url).header(HttpHeaders.AUTHORIZATION, "Bearer test-session")
                    .contentType("application/json").content(body)).andExpect(jsonPath("$.code").value("E2001"));
        }
        verifyNoInteractions(credentials);
        http.perform(post(url).header(HttpHeaders.AUTHORIZATION, "Bearer test-session")
                        .contentType("application/json").content("{\"revision\":1}"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("0000"));
        org.mockito.Mockito.verify(credentials).activateWebhook(12, "mall-a", 1);
    }

    private MockMvc mvc() {
        var session = new MerchantSessionInterceptor();
        ReflectionTestUtils.setField(session, "auth", auth);
        return MockMvcBuilders.standaloneSetup(new DeveloperMallCredentialController(credentials))
                .setControllerAdvice(new MerchantExceptionAdvice())
                .addInterceptors(session)
                .build();
    }

    @Test
    void generatedSecretIsNotCacheableAndStatusHasNoSecret() throws Exception {
        when(auth.current("test-session")).thenReturn(new MerchantIdentityVO(12, "owner@example.test",
                AccountRoleEnum.MALL_DEVELOPER));
        String path = "/merchant/api/v1/developer-malls/mall-a/webhook-key";
        when(credentials.generateWebhook(12, "mall-a", 0)).thenReturn(
                new WebhookSecretVO(1, "test-only"));
        mvc().perform(post(path + "/generate").header(HttpHeaders.AUTHORIZATION, "Bearer test-session")
                .contentType("application/json").content("{\"revision\":0}"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.secret").value("test-only"));
        when(credentials.webhookStatus(12, "mall-a")).thenReturn(
                new WebhookStatusVO(1, null, true, false, true, null));
        mvc().perform(get(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer test-session"))
                .andExpect(jsonPath("$.data.pending").value(true))
                .andExpect(jsonPath("$.data.secret").doesNotExist());
        mvc().perform(post(path + "/activate").header(HttpHeaders.AUTHORIZATION, "Bearer test-session")
                .contentType("application/json").content("{}")).andExpect(jsonPath("$.code").value("E2001"));
    }
}
