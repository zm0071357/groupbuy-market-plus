package groupbuy.ops.cases.workbench;

import groupbuy.ops.domain.mall.operations.adapter.port.MallShopDirectoryPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.workbench.CoreWorkbenchPort;
import groupbuy.ops.domain.workbench.OperationsWorkbenchRepository;
import groupbuy.ops.domain.workbench.WorkbenchViews.Shop;
import groupbuy.ops.domain.workbench.WorkbenchViews.ShopCounts;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CommerceWorkbenchCaseTest {
    @Test
    void onlyQueriesDirectoryForVisibleShopIdsAndKeepsCoreDataWhenItFails() {
        var repository = mock(OperationsWorkbenchRepository.class);
        var core = mock(CoreWorkbenchPort.class);
        var directory = mock(MallShopDirectoryPort.class);
        var service = new CommerceWorkbenchCase(repository, core, directory);
        when(repository.shops("mall-a", 0, 2)).thenReturn(List.of(
                new Shop("a", "external-a", "青禾", "UNKNOWN", 0, 0),
                new Shop("b", "external-b", "白露", "UNKNOWN", 0, 0)));
        when(core.shopCounts("mall-a", List.of("a"))).thenReturn(List.of(new ShopCounts("a", 2, 6)));
        when(directory.lookup("mall-a", List.of("external-a")))
                .thenThrow(new ShopSsoException(503, "SHOP_DIRECTORY_UNAVAILABLE", "商城不可用"));
        var result = service.shops("mall-a", 1, 1);
        assertTrue(result.hasMore());
        assertEquals(List.of(new Shop("a", "external-a", "青禾", "UNKNOWN", 2, 6)), result.items());
        verify(directory).lookup("mall-a", List.of("external-a"));
        verify(repository, never()).saveShopName(anyString(), anyString(), anyString());
    }
}
