package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.ShopAuthorizationConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.ShopAuthorizationConfigurationRepository.View;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.function.Function;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ShopAuthorizationConfigurationCaseTest {
    private static final String URL = "https://shop.example.com/permissions";
    private final DeveloperMallService malls = mock(DeveloperMallService.class);
    private final IDeveloperMallRepository developerMalls = mock(IDeveloperMallRepository.class);
    private final ShopAuthorizationConfigurationRepository configurations = mock(ShopAuthorizationConfigurationRepository.class);
    private final MallBearerPolicyCase policy = mock(MallBearerPolicyCase.class);
    private final ShopAuthorizationConfigurationCase service =
            new ShopAuthorizationConfigurationCase(malls, developerMalls, configurations, policy);

    @BeforeEach
    void lockMall() {
        when(developerMalls.withLockedMall(anyString(), any())).thenAnswer(call ->
                call.<Function<Mall, ?>>getArgument(1).apply(new Mall(call.getArgument(0), "测试商城", 7)));
    }

    @Test
    void permissionIsCheckedBeforeLookingUpConfiguration() {
        doThrow(new MerchantException(MerchantErrorCodeEnum.FORBIDDEN)).when(malls).requirePermission("a", 7, CONFIGURATION);
        assertThrows(MerchantException.class, () -> service.get(7, "a"));
        assertThrows(MerchantException.class, () -> service.save(7, "a", URL, "a".repeat(32), true));
        verifyNoInteractions(configurations);
    }

    @Test
    void rejectsFirstConfigurationAndNewDestinationWithoutCredentialWhenEnabled() {
        when(configurations.findView("a")).thenReturn(Optional.empty(), Optional.of(new View(URL, true, true)));
        assertThrows(MerchantException.class, () -> service.save(7, "a", URL, null, true));
        assertThrows(MerchantException.class, () -> service.save(7, "a", "https://shop.example.com/new", null, null));
        verify(configurations, never()).save(anyString(), anyString(), any(), anyBoolean(), anyBoolean());
    }

    @Test
    void defaultsOffAndClearsPreviousCredentialWhenAddressChangesWithBearerOff() {
        String next = "https://shop.example.com/new";
        when(configurations.findView("a")).thenReturn(Optional.empty(), Optional.of(new View(URL, true, true)));
        assertEquals(new View(URL, false, false), service.save(7, "a", URL, null, null));
        verify(configurations).save("a", URL, null, false, false);
        assertEquals(new View(next, false, false), service.save(7, "a", next, null, false));
        verify(configurations).save("a", next, null, false, false);
    }

    @Test
    void preservesCredentialForUnchangedAddressWhenSwitchingBearerOffAndBackOn() {
        when(configurations.findView("a")).thenReturn(Optional.of(new View(URL, true, true)),
                Optional.of(new View(URL, true, false)));
        assertEquals(new View(URL, true, false), service.save(7, "a", URL, null, false));
        verify(configurations).save("a", URL, null, false, true);
        assertEquals(new View(URL, true, true), service.save(7, "a", URL, null, true));
        verify(configurations).save("a", URL, null, true, true);
    }

    @Test
    void requiresCredentialUnderGlobalPolicyEvenWhenEndpointIsDisabled() {
        when(policy.isGlobalEnabled("a")).thenReturn(true);
        assertThrows(MerchantException.class, () -> service.save(7, "a", URL, null, false));
        assertEquals(new View(URL, true, false), service.save(7, "a", URL, "a".repeat(32), false));
    }
}
