package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository.EndpointChange;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository.View;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MallSkuConfigurationCaseTest {
    private static final String MALL = "mall-a";
    private static final String SEARCH = "https://mall.example/sku/search";
    private static final String VERIFY = "https://mall.example/sku/verify";
    private static final String CREDENTIAL = "test-only-authorization-credential-01";
    private final IDeveloperMallRepository malls = mock(IDeveloperMallRepository.class);
    private final MallSkuConfigurationRepository configurations = mock(MallSkuConfigurationRepository.class);
    private final MallBearerPolicyCase bearerPolicy = mock(MallBearerPolicyCase.class);
    private final MallSkuConfigurationCase service =
            new MallSkuConfigurationCase(mock(DeveloperMallService.class), malls, configurations, bearerPolicy);

    @BeforeEach
    void lockMall() {
        when(malls.withLockedMall(eq(MALL), any())).thenAnswer(call ->
                call.<Function<Mall, ?>>getArgument(1).apply(new Mall(MALL, "测试商城", 7)));
    }

    @Test
    void configuresSearchIndependentlyAndDefaultsItsBearerSwitchOff() {
        var result = service.save(7, MALL, SEARCH, null, null, null, null, null, null);
        assertEquals(SEARCH, result.searchUrl());
        assertNull(result.verifyUrl());
        assertFalse(result.searchBearerEnabled());
        verify(configurations).save(MALL, new EndpointChange(SEARCH, false, null, false), null, false);
    }

    @Test
    void exactLegacyCredentialRetryKeepsSharedModeUntilAnEndpointIsUpdatedIndependently() {
        when(configurations.findView(MALL)).thenReturn(Optional.empty());
        View firstSave = service.save(7, MALL, SEARCH, VERIFY, CREDENTIAL, null, null, null, null);
        assertTrue(firstSave.legacySharedCredential());
        when(configurations.findView(MALL)).thenReturn(Optional.of(firstSave));
        assertEquals(firstSave, service.save(7, MALL, SEARCH, VERIFY, CREDENTIAL, null, null, null, null));

        View split = service.save(7, MALL, null, null, null, CREDENTIAL + "-search", null, true, null);
        assertFalse(split.legacySharedCredential());
        assertTrue(split.verifyCredentialConfigured());
        verify(configurations).save(MALL, new EndpointChange(SEARCH, true, CREDENTIAL + "-search", false), null, false);
        when(configurations.findView(MALL)).thenReturn(Optional.of(split));
        assertThrows(MerchantException.class,
                () -> service.save(7, MALL, SEARCH, VERIFY, CREDENTIAL, null, null, null, null));
    }
}
