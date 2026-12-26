package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.cases.mall.integration.*;
import groupbuy.ops.domain.account.merchant.model.valobj.*;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import groupbuy.ops.trigger.http.exception.MerchantExceptionAdvice;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DeveloperToolsHttpTest {
    @Test void usesSessionActorNoStoreAndNoSensitiveInputInOutput() throws Exception {
        var integration=mock(DeveloperIntegrationCase.class);
        var logs=mock(DeveloperLogCase.class);
        var auth=mock(IMerchantAuthCaseService.class);
        when(auth.current("session")).thenReturn(new MerchantIdentityVO(7,"test@example.test",AccountRoleEnum.MALL_DEVELOPER));
        var session=new MerchantSessionInterceptor();
        ReflectionTestUtils.setField(session,"auth",auth);
        var mvc=MockMvcBuilders.standaloneSetup(new DeveloperToolsController(integration,logs))
                .setControllerAdvice(new MerchantExceptionAdvice()).addInterceptors(session).build();
        var base="/merchant/api/v1/developer-malls/a/tools";
        mvc.perform(get(base+"/logs").param("kind","API")).andExpect(status().isUnauthorized());
        when(integration.probe(eq(7L),eq("a"),any())).thenReturn(new Result("req","SHOP_AUTH",true,"OK",200,15,"ALLOWED"));
        mvc.perform(post(base+"/probe").header("Authorization","Bearer session").contentType("application/json")
                        .content("{\"operation\":\"SHOP_AUTH\",\"sessionId\":\"never-echo\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.data.sessionId").doesNotExist()).andExpect(jsonPath("$.data.passed").value(true));
        when(logs.calls(7,"a","API",null,null,null,null,null,0,30,0)).thenReturn(new Page(List.of(),null));
        mvc.perform(get(base+"/logs").param("kind","API").header("Authorization","Bearer session"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(post(base+"/simulate").header("Authorization","Bearer session").contentType("application/json")
                .content("{}")).andExpect(status().isBadRequest());
        verify(integration,never()).simulate(anyLong(),anyString(),any());
    }
}
