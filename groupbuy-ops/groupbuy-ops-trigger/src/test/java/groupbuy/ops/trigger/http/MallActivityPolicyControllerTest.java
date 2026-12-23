package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.mall.management.MallActivityPolicyCase;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.domain.mall.management.adapter.repository.MallActivityPolicyRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallActivityPolicy;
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

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static org.hamcrest.Matchers.contains;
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

class MallActivityPolicyControllerTest {
    private static final String MALL = "mall-a";
    private static final String OPERATOR = "employee-1";
    private static final String MALL_LOGIN = "mall-login-1";
    private static final String TOKEN = "a".repeat(43);
    private static final String PATH = "/workspace/api/v1/mall/activity-policy";
    private static final String VALID_PAYLOAD = "{\"enabledPlayTypes\":[\"ORDINARY\"],\"enabledDiscountStrategies\":[\"ZJ\",\"ZK\"]}";

    private final MallOperationsAuthorizationPort authorization = mock(MallOperationsAuthorizationPort.class);
    private final ShopSsoMallPort malls = mock(ShopSsoMallPort.class);
    private final MallOperationsTokenPort tokens = mock(MallOperationsTokenPort.class);
    private final MallActivityPolicyRepository rules = mock(MallActivityPolicyRepository.class);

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
        var controller = new MallActivityPolicyController(new MallActivityPolicyCase(rules, gameplays), sessions, request);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ShopSsoExceptionAdvice()).build();
    }

    @Test
    void returnsDefaultsAndSavesTheSelectionForTheAuthorizedMall() throws Exception {
        mvc.perform(authenticated(get(PATH)).param("mallId", "mall-b"))
                .andExpect(status().isOk()).andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.enabledPlayTypes").value(contains("ORDINARY", "LADDER", "OLD_BRINGS_NEW")))
                .andExpect(jsonPath("$.data.enabledDiscountStrategies").value(contains("ZJ", "MJ", "ZK", "MZK", "N")))
                .andExpect(jsonPath("$.data.platformAllowedPlayTypes").doesNotExist());

        mvc.perform(payload(VALID_PAYLOAD).param("mallId", "mall-b").header("X-Workspace-Activity", "interactive"))
                .andExpect(status().isOk()).andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.enabledPlayTypes").value(contains("ORDINARY")))
                .andExpect(jsonPath("$.data.enabledDiscountStrategies").value(contains("ZJ", "ZK")));
        verify(authorization, times(2)).verifyOperations(MALL, OPERATOR, MALL_LOGIN);
        verify(gameplays).withMallPolicyLock(eq(MALL), any());
        verify(rules).save(MALL, new MallActivityPolicy(1, 5));
        verify(tokens).renewOperations(TOKEN);
    }

    @Test
    void rejectsSessionsWithoutMallOperationsAuthorization() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        when(authorization.verifyOperations(MALL, OPERATOR, MALL_LOGIN)).thenReturn(new Decision("SHOP_ACCESS_DENIED", null));

        mvc.perform(payload(VALID_PAYLOAD)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));
        verifyNoInteractions(rules, gameplays);
    }

    @Test
    void permitsClosingAllPlaysAndDiscountStrategies() throws Exception {
        mvc.perform(payload("{\"enabledPlayTypes\":[],\"enabledDiscountStrategies\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabledPlayTypes").isEmpty())
                .andExpect(jsonPath("$.data.enabledDiscountStrategies").isEmpty());
        verify(rules).save(MALL, new MallActivityPolicy(0, 0));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"enabledPlayTypes\":[\"SKIP_GROUP\"],\"enabledDiscountStrategies\":[]}",
            "{\"enabledPlayTypes\":[\"ORDINARY\",\"ORDINARY\"],\"enabledDiscountStrategies\":[]}",
            "{\"enabledPlayTypes\":[],\"enabledDiscountStrategies\":[\"ZJ\",\"ZJ\"]}",
            "{\"enabledPlayTypes\":[],\"enabledDiscountStrategies\":[\"DISCOUNT\"]}",
            "{\"enabledPlayTypes\":[null],\"enabledDiscountStrategies\":[]}"
    })
    void rejectsMissingUnknownAndRepeatedSettings(String body) throws Exception {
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
