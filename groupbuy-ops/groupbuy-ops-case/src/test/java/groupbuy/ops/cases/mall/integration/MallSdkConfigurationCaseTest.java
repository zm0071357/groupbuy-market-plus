package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.*;
import groupbuy.ops.domain.mall.integration.model.valobj.StandardEndpointPlan.*;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MallSdkConfigurationCaseTest {
    private static final String ID = "mall-a", BASE = "https://shop.example.com/groupbuy";
    private final DeveloperMallService permissions = mock(DeveloperMallService.class);
    private final IDeveloperMallRepository malls = mock(IDeveloperMallRepository.class);
    private final ShopAuthorizationConfigurationRepository auth = mock(ShopAuthorizationConfigurationRepository.class);
    private final MallShopDirectoryConfigurationRepository shops = mock(MallShopDirectoryConfigurationRepository.class);
    private final MallSkuConfigurationRepository sku = mock(MallSkuConfigurationRepository.class);
    private final MallCustomerProfileConfigurationRepository customers = mock(MallCustomerProfileConfigurationRepository.class);
    private final MallBearerPolicyCase bearer = new MallBearerPolicyCase(permissions,malls,mock(MallBearerPolicyRepository.class));
    private final MallSdkConfigurationCase service = new MallSdkConfigurationCase(permissions,malls,bearer,
            new ShopAuthorizationConfigurationCase(permissions,malls,auth,bearer),
            new MallShopDirectoryConfigurationCase(permissions,malls,shops,bearer),
            new MallSkuConfigurationCase(permissions,malls,sku,bearer),
            new MallCustomerProfileConfigurationCase(permissions,malls,customers,bearer));

    @BeforeEach void setup() {
        when(malls.withLockedMall(eq(ID), any())).thenAnswer(call ->
                call.<Function<Mall, ?>>getArgument(1).apply(new Mall(ID, "清和商城", 12)));
        when(malls.serviceConfigRevision(ID)).thenReturn(7L);
        when(auth.allowsAddress(eq(ID),anyString())).thenReturn(true);
        when(shops.allowsAddress(eq(ID),anyString())).thenReturn(true);
        when(sku.allowsAddress(eq(ID),anyString())).thenReturn(true);
    }

    private Draft draft(boolean enableAll, boolean replace) {
        var off = new Change(false, "AUTO");
        return new Draft("v1","7",BASE+"/",false,enableAll,Map.of(
                "shop-auth", replace ? new Change(true,"REPLACE") : off,
                "shop-profile", off,"sku-search",off,"sku-verify",off));
    }

    @Test void previewAndSaveDoNotMutateUnselectedServicesOrSaveCallback() {
        var preview = service.preview(12, ID, draft(false,false));
        assertTrue(preview.canApply());
        assertEquals(BASE+"/trade/notify", preview.suggestedCallbackUrl());
        verify(sku,never()).save(anyString(),any(),any(),anyBoolean());
        service.apply(12, ID, draft(false,false), Map.of());
        verify(malls).advanceServiceConfigRevision(ID,7L);
        verify(auth).save(ID,BASE+"/shop/authorize",null,false,false);
        verify(sku).save(eq(ID),any(),any(),eq(false));
        verify(customers,never()).save(anyString(),any(),any(),anyBoolean(),anyBoolean());
    }

    @Test void previewRechecksAllowListAndProtectsGlobalPolicy() {
        when(sku.allowsAddress(ID,BASE+"/sku/verify")).thenReturn(false);
        var result = service.preview(12, ID, draft(false,false));
        assertFalse(result.canApply());
        assertTrue(result.items().stream().anyMatch(item -> item.issues().contains("URL_NOT_ALLOWED")));
        assertThrows(MerchantException.class, () -> service.apply(12,ID,draft(false,false), Map.of()));
        verify(auth,never()).save(anyString(),any(),any(),anyBoolean(),anyBoolean());
        when(customers.findView(ID)).thenReturn(Optional.of(
                new MallCustomerProfileConfigurationRepository.View("https://old.test/user",false,false)));
        assertTrue(service.preview(12,ID,draft(true,false)).items().stream()
                .anyMatch(item -> item.issues().contains("GLOBAL_CREDENTIAL_MISSING")));
    }

    @Test void staleVersionAndRevokedMemberCannotWrite() {
        when(malls.serviceConfigRevision(ID)).thenReturn(8L);
        assertEquals(MerchantErrorCodeEnum.CONFLICT,assertThrows(MerchantException.class,
                () -> service.apply(12,ID,draft(false,false),Map.of())).getError());
        doThrow(new MerchantException(MerchantErrorCodeEnum.FORBIDDEN)).when(permissions).requirePermission(ID,12,CONFIGURATION);
        assertEquals(MerchantErrorCodeEnum.FORBIDDEN,assertThrows(MerchantException.class,
                () -> service.snapshot(12,ID)).getError());
        verifyNoInteractions(auth,shops,sku,customers);
    }

    @Test void acceptsOnlyExplicitReplacementsAndNeverEchoesCredentials() {
        var d = draft(false,true);
        assertThrows(MerchantException.class, () -> service.apply(12,ID,d,Map.of()));
        String token = "x".repeat(32);
        var result = service.apply(12,ID,d,Map.of("shop-auth",token));
        assertFalse(result.toString().contains(token));
        verify(auth).save(ID,BASE+"/shop/authorize",token,true,false);
    }
}
