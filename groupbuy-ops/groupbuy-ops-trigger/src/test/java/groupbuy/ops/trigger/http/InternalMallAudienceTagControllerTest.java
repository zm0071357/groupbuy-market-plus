package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.catalog.InternalMallAudienceTagApi;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Page;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.domain.mall.catalog.service.MallAudienceTagService;
import groupbuy.ops.trigger.http.exception.OpsExceptionAdvice;
import groupbuy.ops.trigger.http.security.ShopIntakeServiceInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InternalMallAudienceTagControllerTest {
    private static final String TOKEN = "integration-test-only-credential-aa";
    private final MallAudienceTagService service = mock(MallAudienceTagService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new InternalMallAudienceTagController(service))
            .addInterceptors(new ShopIntakeServiceInterceptor(TOKEN))
            .setControllerAdvice(new OpsExceptionAdvice()).build();

    @Test
    void rejectsUntrustedCallsBeforeReadingMallCatalog() throws Exception {
        mvc.perform(get(InternalMallAudienceTagApi.BASE)
                        .header("Authorization", "Bearer other")
                        .header("X-Mall-Id", "mall-a"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void usesOnlyAuthenticatedMallScopeAndReturnsDisabledTags() throws Exception {
        var tag = new MallAudienceTag(8L, "gold", "金卡会员", false, true);
        when(service.list("mall-a", "金", "2", 10, Scope.ALL)).thenReturn(new Page(List.of(tag), null));

        mvc.perform(get(InternalMallAudienceTagApi.BASE)
                        .header("Authorization", "Bearer " + TOKEN)
                        .header("X-Mall-Id", "mall-a")
                        .param("mallId", "mall-b").param("keyword", "金").param("cursor", "2").param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.items[0].tagId").value("gold"))
                .andExpect(jsonPath("$.data.items[0].enabled").value(false));
        verify(service).list("mall-a", "金", "2", 10, Scope.ALL);
    }
}
