package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.port.DeveloperCorePort;
import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import groupbuy.ops.domain.mall.operations.adapter.port.MallShopDirectoryPort;
import groupbuy.ops.domain.shop.access.adapter.port.ShopAuthorizationPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.Test;
import java.util.*;
import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeveloperIntegrationCaseTest {
    private final DeveloperMallService access = mock(DeveloperMallService.class);
    private final ShopAuthorizationPort auth = mock(ShopAuthorizationPort.class);
    private final ShopSkuPort sku = mock(ShopSkuPort.class);
    private final MallShopDirectoryPort shops = mock(MallShopDirectoryPort.class);
    private final DeveloperCorePort core = mock(DeveloperCorePort.class);
    private final DeveloperLogRepository logs = mock(DeveloperLogRepository.class);
    private final DeveloperIntegrationCase service = new DeveloperIntegrationCase(access,
            mock(IDeveloperMallRepository.class),core,auth,shops,sku,logs);

    @Test void revokedMemberCannotProbeOrChangeTarget() {
        doThrow(new MerchantException(MerchantErrorCodeEnum.FORBIDDEN)).when(access).requirePermission("m",4,INTEGRATION);
        doThrow(new MerchantException(MerchantErrorCodeEnum.FORBIDDEN)).when(access).requirePermission("m",4,CONFIGURATION);
        assertThrows(MerchantException.class, () -> service.probe(4,"m",null));
        assertThrows(MerchantException.class, () -> service.simulate(4,"m","TEAM_SUCCESS"));
        assertThrows(MerchantException.class, () -> service.configure(4,"m",""));
        verifyNoInteractions(core,sku,shops,auth,logs);
    }

    @Test void probesUseConfiguredGatewaysAndNeverReturnPersonalData() {
        when(auth.verify("a","worker","session-secret","s")).thenReturn(
                new ShopAuthorization("ALLOWED","VIEW","v1","ACTIVE","v2","私有店铺"));
        when(shops.lookup("a",List.of("s"))).thenReturn(Map.of("s",new MallShopDirectoryPort.ShopMetadata("私有店铺","ACTIVE")));
        when(sku.search("a","s","茶",null,10)).thenReturn(new ShopSkuPort.Page(List.of(),null));
        when(sku.verify("a","s",List.of("item"))).thenReturn(new ShopSkuPort.Verification("ACTIVE",
                List.of(new ShopSkuPort.Sku("item","商品",null,null,null,"OFF_SHELF")),null,null,null,null));
        when(core.profile("a","person")).thenReturn(new ProfileCheck(200,"OK",List.of("completedOrderCount")));
        for (String name : List.of("SHOP_AUTH","SHOP_PROFILE","SKU_SEARCH","SKU_VERIFY","CUSTOMER")) {
            var q = new Probe(name,"s","worker","session-secret","茶","item","person");
            var result = service.probe(3,"a",q);
            assertFalse(q.toString().contains("session-secret"));
            assertFalse(result.toString().contains("私有店铺"));
            assertFalse(result.toString().contains("person"));
            assertTrue(result.passed(),name);
            if ("CUSTOMER".equals(name)) assertEquals(200,result.httpStatus());
        }
        verify(sku).verify("a","s",List.of("item"));
        verify(core).profile("a","person");
    }

    @Test void readinessUsesOnlyRecentUsageOfCurrentMallAndDoesNotDiscloseTestAddress() {
        when(core.status("a")).thenReturn(new State(true,true,true,"https://private.test/trade/test-notify"));
        when(logs.lastAuthenticatedCall("a")).thenReturn(java.time.Instant.EPOCH);
        var status = service.readiness(3,"a");
        assertEquals(java.time.Instant.EPOCH,status.lastAuthenticatedAt());
        assertFalse(status.toString().contains("private.test"));
        verify(access).requirePermission("a",3,INTEGRATION);
    }

    @Test void invalidRequestsDoNotReachMall() {
        for (String type : List.of("OTHER","SKU_VERIFY","SHOP_AUTH","CUSTOMER")) {
            assertThrows(MerchantException.class, () -> service.probe(12,"mall",
                    new Probe(type,"s",null,null,null,"bad sku",null)));
        }
        verifyNoInteractions(sku,auth,shops,core);
    }
}
