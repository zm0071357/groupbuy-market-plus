package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.mall.integration.MallSkipGroupThresholdCase;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkipGroupThresholdRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.MallSkipGroupThresholdVO;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsAuthorizationPort;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsAuthorizationPort.Decision;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsTokenPort;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession.Grant;
import groupbuy.ops.domain.shop.access.adapter.port.ShopSsoMallPort;
import groupbuy.ops.trigger.http.exception.ShopSsoExceptionAdvice;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;
import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.CACHE_CONTROL;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MallSkipGroupThresholdControllerTest {
    private static final String MALL = "mall-a";
    private static final String OPERATOR = "employee-1";
    private static final String MALL_LOGIN = "mall-login-1";
    private static final String TOKEN = "a".repeat(43);
    private static final String PATH = "/workspace/api/v1/mall/skip-group-threshold";
    private static final String VALID_PAYLOAD = "{\"enabled\":true,\"requiredOrders\":3}";

    private final MallOperationsAuthorizationPort authorization = mock(MallOperationsAuthorizationPort.class);
    private final ShopSsoMallPort malls = mock(ShopSsoMallPort.class);
    private final MallOperationsTokenPort tokens = mock(MallOperationsTokenPort.class);
    private final MallSkipGroupThresholdRepository rules = mock(MallSkipGroupThresholdRepository.class);

    private final MallGameplayRepository gameplays = mock(MallGameplayRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var grant = new Grant(MALL, OPERATOR, MALL_LOGIN, "v1");
        when(tokens.findOperationsSession(TOKEN)).thenReturn(Optional.of(new MallOperationsSession(grant, "商城 A")));
        when(malls.findEnabledName(MALL)).thenReturn(Optional.of("商城 A"));
        when(authorization.verifyOperations(MALL, OPERATOR, MALL_LOGIN)).thenReturn(new Decision("ALLOWED", "v1"));

        var request = mock(HttpServletRequest.class);
        when(request.getHeaders(AUTHORIZATION)).thenAnswer(call -> currentRequest().getHeaders(AUTHORIZATION));
        when(request.getHeader("X-Workspace-Activity")).thenAnswer(call -> currentRequest().getHeader("X-Workspace-Activity"));

        when(gameplays.withMallPolicyLock(eq(MALL), any())).thenAnswer(invocation -> {
            Supplier<?> operation = invocation.getArgument(1);
            return operation.get();
        });

        var sessions = new MallOperationsSsoCaseService(authorization, malls, tokens);
        var controller = new MallSkipGroupThresholdController(new MallSkipGroupThresholdCase(rules, gameplays), sessions, request);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ShopSsoExceptionAdvice()).build();
    }

    @Test
    void readsDefaultsAndSavesThresholdsForTheAuthorizedMall() throws Exception {
        mvc.perform(authenticated(get(PATH)).param("mallId", "mall-b"))
                .andExpect(status().isOk()).andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.enabled").value(false))
                .andExpect(jsonPath("$.data.requiredOrders").value(2))
                .andExpect(jsonPath("$.data.platformAllowed").doesNotExist());

        mvc.perform(payload(VALID_PAYLOAD).param("mallId", "mall-b").header("X-Workspace-Activity", "interactive"))
                .andExpect(status().isOk()).andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.requiredOrders").value(3))
                .andExpect(jsonPath("$.data.platformAllowed").doesNotExist());
        verify(authorization, times(2)).verifyOperations(MALL, OPERATOR, MALL_LOGIN);
        verify(rules).find(MALL);
        verify(gameplays).withMallPolicyLock(eq(MALL), any());
        verify(rules).save(MALL, new MallSkipGroupThresholdVO(true, 3));
        verify(tokens).renewOperations(TOKEN);
    }

    @Test
    void rejectsAbsentAndNonOperationsSessions() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        for (String outOfScope : new String[] {"shop", "developer"}) {
            String scopeToken = (outOfScope + "x".repeat(43)).substring(0, 43);
            when(tokens.findOperationsSession(scopeToken)).thenReturn(Optional.empty());
            mvc.perform(get(PATH).header(AUTHORIZATION, "Bearer " + scopeToken))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("SHOP_SESSION_INVALID"));
            mvc.perform(put(PATH).header(AUTHORIZATION, "Bearer " + scopeToken).contentType(APPLICATION_JSON).content(VALID_PAYLOAD))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("SHOP_SESSION_INVALID"));
        }
        verifyNoInteractions(authorization, rules);
    }

    @Test
    void requiresStillValidMallAuthorizationWhenSaving() throws Exception {
        mvc.perform(authenticated(get(PATH))).andExpect(status().isOk());
        when(authorization.verifyOperations(MALL, OPERATOR, MALL_LOGIN)).thenReturn(new Decision("SHOP_ACCESS_DENIED", null));

        mvc.perform(payload(VALID_PAYLOAD)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));
        verify(authorization, times(2)).verifyOperations(MALL, OPERATOR, MALL_LOGIN);
        verify(tokens).revokeOperations(TOKEN);
        verify(rules).find(MALL);
        org.mockito.Mockito.verifyNoMoreInteractions(rules);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"requiredOrders\":3}",
            "{\"enabled\":null,\"requiredOrders\":3}",
            "{\"enabled\":\"true\",\"requiredOrders\":3}",
            "{\"enabled\":1,\"requiredOrders\":3}",
            "{\"enabled\":true,\"requiredOrders\":null}",
            "{\"enabled\":true,\"requiredOrders\":3.0}",
            "{\"enabled\":true,\"requiredOrders\":\"3\"}",
            "{\"enabled\":true,\"requiredOrders\":true}",
            "{\"enabled\":true,\"requiredOrders\":0}",
            "{\"enabled\":true,\"requiredOrders\":-1}",
            "{\"enabled\":true,\"requiredOrders\":2147483648}"
    })
    void rejectsMissingNullCoercibleAndOutOfRangeThresholds(String body) throws Exception {
        mvc.perform(payload(body)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SHOP_SSO_INVALID_REQUEST"));
        verifyNoInteractions(rules);
    }

    private static HttpServletRequest currentRequest() {
        return ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
    }

    private static MockHttpServletRequestBuilder payload(String body) {
        return authenticated(put(PATH)).contentType(APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer " + TOKEN);
    }
}
