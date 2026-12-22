package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.cases.workbench.CommerceWorkbenchCase;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.domain.workbench.WorkbenchFilter;
import groupbuy.ops.domain.workbench.WorkbenchViews.Page;
import groupbuy.ops.domain.workbench.WorkbenchViews.Order;
import groupbuy.ops.trigger.http.exception.ShopSsoExceptionAdvice;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CommerceWorkbenchControllerTest {
    @Test
    void exactShopOrderQueryKeepsSessionScopeAndSkipsDateFilter() throws Exception {
        var request = new MockHttpServletRequest();
        String token = "a".repeat(43);
        request.addHeader("Authorization", "Bearer " + token);
        var mall = mock(MallOperationsSsoCaseService.class);
        var shop = mock(ShopSsoCaseService.class);
        var session = mock(ShopWorkspaceSession.class);
        var workbench = mock(CommerceWorkbenchCase.class);
        when(session.mallId()).thenReturn("mall-a");
        when(session.merchantId()).thenReturn("shop-a");
        when(shop.authorize(token, false)).thenReturn(session);
        when(workbench.orders(eq("mall-a"), any())).thenReturn(new Page<Order>(List.of(), 1, 20, false));
        var mvc = MockMvcBuilders.standaloneSetup(new CommerceWorkbenchController(mall, shop, workbench, request))
                .setControllerAdvice(new ShopSsoExceptionAdvice()).build();

        mvc.perform(get("/workspace/api/v1/shop/orders").param("mallId", "other-mall").param("merchantId", "other-shop")
                    .param("outTradeNo", "ALL").param("from", "2026-12-01T00:00:00Z").param("to", "2026-12-04T00:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isArray());

        var filter = ArgumentCaptor.forClass(WorkbenchFilter.class);
        verify(workbench).orders(eq("mall-a"), filter.capture());
        assertEquals("shop-a", filter.getValue().merchantId());
        assertEquals("ALL", filter.getValue().outTradeNo());
        assertNull(filter.getValue().from());
        assertNull(filter.getValue().to());
        verifyNoInteractions(mall);
    }
}
