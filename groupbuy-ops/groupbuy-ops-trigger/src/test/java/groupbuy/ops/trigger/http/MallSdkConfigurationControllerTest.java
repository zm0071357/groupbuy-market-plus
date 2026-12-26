package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.cases.mall.integration.MallSdkConfigurationCase;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.mall.integration.model.valobj.StandardEndpointPlan.View;
import groupbuy.ops.trigger.http.exception.MerchantExceptionAdvice;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MallSdkConfigurationControllerTest {
    @Test void sessionControlsAccessAndPreviewNeverTakesSecrets() throws Exception {
        var auth = mock(IMerchantAuthCaseService.class);
        when(auth.current("dev")).thenReturn(new MerchantIdentityVO(12,"a@example.test",AccountRoleEnum.MALL_DEVELOPER));
        var session = new MerchantSessionInterceptor();
        ReflectionTestUtils.setField(session,"auth",auth);
        var service = mock(MallSdkConfigurationCase.class);
        when(service.snapshot(12,"mall-a")).thenReturn(new View("7",false,List.of(),false,null,null));
        var mvc = MockMvcBuilders.standaloneSetup(new MallSdkConfigurationController(service))
                .addInterceptors(session).setControllerAdvice(new MerchantExceptionAdvice()).build();
        String path = "/merchant/api/v1/developer-malls/mall-a/sdk-configuration";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization","Bearer dev")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.data.revision").value("7"))
                .andExpect(jsonPath("$.data.credentials").doesNotExist());
        mvc.perform(post(path+"/preview").header("Authorization","Bearer dev").contentType("application/json")
                .content("""
                    {"version":"v1","revision":"7","baseUrl":"https://test.example","includeCustomer":false,
                     "enableGlobalBearer":false,"endpoints":{"shop-auth":{"bearerEnabled":true,"credentialAction":"REPLACE"}},
                     "credentials":{"shop-auth":"must-not-be-forwarded"}}
                    """)).andExpect(status().isBadRequest());
        verify(service,never()).preview(anyLong(),anyString(),any());
    }
}
