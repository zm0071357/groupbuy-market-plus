package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.activity.campaign.ShopCampaignEnrollmentCase;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Page;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Enrollment;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.trigger.http.exception.ShopSsoExceptionAdvice;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ShopWorkspaceCampaignControllerTest {
    @Test
    void historyAndSelectedCampaignUseOnlyBoundShopSession() throws Exception {
        var authentication = mock(ShopSsoCaseService.class);
        var enrollments = mock(ShopCampaignEnrollmentCase.class);
        var shopSession = mock(ShopWorkspaceSession.class);
        String token = "a".repeat(43);
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        when(authentication.authorize(token, false)).thenReturn(shopSession);
        when(enrollments.listShop(shopSession, null, 1, 20)).thenReturn(new Page<Enrollment>(List.of(), 1, 20, false));
        when(enrollments.listShop(shopSession, 42L, 1, 20)).thenReturn(new Page<Enrollment>(List.of(), 1, 20, false));
        var mvc = MockMvcBuilders.standaloneSetup(new ShopWorkspaceCampaignController(authentication, enrollments, request))
                .setControllerAdvice(new ShopSsoExceptionAdvice()).build();

        mvc.perform(get("/workspace/api/v1/shop/campaigns/submissions").param("merchantId", "foreign"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
        mvc.perform(get("/workspace/api/v1/shop/campaigns/42/submissions").param("mallId", "foreign"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
        verify(enrollments).listShop(shopSession, null, 1, 20);
        verify(enrollments).listShop(shopSession, 42L, 1, 20);
    }
}
