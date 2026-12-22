package groupbuy.ops.cases.shop.access;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.adapter.port.ShopWorkspaceQueryPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShopWorkspaceQueryCaseTest {
    private final ShopSsoCaseService authentication = mock(ShopSsoCaseService.class);
    private final ShopWorkspaceQueryPort core = mock(ShopWorkspaceQueryPort.class);
    private final ShopWorkspaceQueryCase queries = new ShopWorkspaceQueryCase(authentication, core);

    @Test
    void validatesBeforeQueryAndUsesOnlyTheShopFromTheSession() {
        ShopWorkspaceSession session = mock(ShopWorkspaceSession.class);
        when(authentication.authorize("token", false)).thenReturn(session);
        when(session.mallId()).thenReturn("mall");
        when(session.merchantId()).thenReturn("merchant");
        var result = new ShopWorkspaceQueryPort.Page<ShopWorkspaceQueryPort.Activity>(List.of(), 1, 20, false);
        when(core.activities("mall", "merchant", 1, 20)).thenReturn(result);
        assertEquals(result, queries.activities("token", true, 1, 20));
        var order = inOrder(authentication, core);
        order.verify(authentication).authorize("token", false);
        order.verify(core).activities("mall", "merchant", 1, 20);
        order.verify(authentication).recordActivity("token", session);
    }

    @Test
    void doesNotQueryOrRenewAfterAuthorizationFails() {
        when(authentication.authorize("token", false)).thenThrow(ShopSsoException.unavailable());
        assertThrows(ShopSsoException.class, () -> queries.activities("token", true, 1, 20));
        verifyNoInteractions(core);
        verify(authentication, never()).recordActivity(anyString(), any());
    }
}
