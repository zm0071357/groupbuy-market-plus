package groupbuy.ops.trigger.http;

import groupbuy.ops.cases.mall.catalog.MallOperationsAudienceTagCase;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.domain.mall.catalog.adapter.repository.MallAudienceTagRepository;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.domain.mall.catalog.service.MallAudienceTagService;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkspaceAudienceTagControllerTest {
    private static final String PATH = "/workspace/api/v1/mall/audience-tags";
    private static final String MALL = "mall-a";
    private static final String TOKEN = "a".repeat(43);
    private static final String CREATE = """
            {"tagId":"gold","tagName":"金卡会员","enabled":true,"availableToShops":true}
            """;
    private static final String UPDATE = """
            {"tagName":"金卡会员","enabled":false,"availableToShops":true}
            """;

    private final MallOperationsAuthorizationPort authorization = mock(MallOperationsAuthorizationPort.class);
    private final ShopSsoMallPort malls = mock(ShopSsoMallPort.class);
    private final MallOperationsTokenPort tokens = mock(MallOperationsTokenPort.class);
    private final MallAudienceTagRepository repository = mock(MallAudienceTagRepository.class);
    private final MallGameplayRepository gameplays = mock(MallGameplayRepository.class);
    private final ShopSsoCaseService shopSessions = mock(ShopSsoCaseService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var grant = new Grant(MALL, "operator", "login", "v1");
        when(tokens.findOperationsSession(TOKEN)).thenReturn(Optional.of(new MallOperationsSession(grant, "商城 A")));
        when(malls.findEnabledName(MALL)).thenReturn(Optional.of("商城 A"));
        when(authorization.verifyOperations(MALL, "operator", "login")).thenReturn(new Decision("ALLOWED", "v1"));
        when(gameplays.withMallPolicyLock(eq(MALL), any())).thenAnswer(call -> {
            Supplier<?> operation = call.getArgument(1);
            return operation.get();
        });
        var request = mock(HttpServletRequest.class);
        when(request.getHeaders(AUTHORIZATION)).thenAnswer(call -> currentRequest().getHeaders(AUTHORIZATION));
        when(request.getHeader("X-Workspace-Activity")).thenAnswer(call -> currentRequest().getHeader("X-Workspace-Activity"));
        var tags = new MallAudienceTagService(repository);
        var management = new MallOperationsAudienceTagCase(tags, gameplays);
        var sessions = new MallOperationsSsoCaseService(authorization, malls, tokens);
        var controller = new WorkspaceAudienceTagController(tags, management, sessions, shopSessions, request);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ShopSsoExceptionAdvice()).build();
    }

    @Test
    void catalogManagementIncludesDisabledTagsAndUsesAuthorizedMall() throws Exception {
        var enabled = new MallAudienceTag(1, "gold", "金卡会员", true, true);
        var disabled = new MallAudienceTag(2, "old", "旧标签", false, false);
        when(repository.page(MALL, null, 0, 21, Scope.ALL)).thenReturn(List.of(enabled, disabled));
        when(repository.page(MALL, null, 0, 21, Scope.MALL)).thenReturn(List.of(enabled));

        mvc.perform(authenticated(get(PATH)).param("mallId", "mall-b").param("includeDisabled", "true"))
                .andExpect(status().isOk()).andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.items[1].enabled").value(false));
        mvc.perform(authenticated(get(PATH))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1));
        verify(authorization, times(2)).verifyOperations(MALL, "operator", "login");
    }

    @Test
    void createsAndUpdatesUsingTheMallPolicyLockAndSessionMall() throws Exception {
        var enabled = new MallAudienceTag(1, "gold", "金卡会员", true, true);
        var disabled = new MallAudienceTag(1, "gold", "金卡会员", false, true);
        when(repository.insert(MALL, "gold", "金卡会员", true, true)).thenReturn(enabled);
        when(repository.update(MALL, "gold", "金卡会员", false, true)).thenReturn(disabled);

        mvc.perform(authenticated(post(PATH)).param("mallId", "mall-b")
                        .header("X-Workspace-Activity", "interactive").contentType(APPLICATION_JSON).content(CREATE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.tagId").value("gold"));
        mvc.perform(authenticated(put(PATH + "/gold")).param("mallId", "mall-b")
                        .header("X-Workspace-Activity", "interactive").contentType(APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(false));

        verify(gameplays, times(2)).withMallPolicyLock(eq(MALL), any());
        verify(repository).insert(MALL, "gold", "金卡会员", true, true);
        verify(repository).update(MALL, "gold", "金卡会员", false, true);
        verify(tokens, times(2)).renewOperations(TOKEN);
    }

    @Test
    void rejectsMissingUnscopedAndRevokedSessionsBeforeReadingOrWritingTags() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(post(PATH).header(AUTHORIZATION, "Bearer " + "b".repeat(43))
                        .contentType(APPLICATION_JSON).content(CREATE))
                .andExpect(status().isUnauthorized());
        when(authorization.verifyOperations(MALL, "operator", "login")).thenReturn(new Decision("SHOP_ACCESS_DENIED", null));
        mvc.perform(authenticated(put(PATH + "/gold")).contentType(APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SHOP_ACCESS_DENIED"));
        verifyNoInteractions(repository, gameplays, shopSessions);
    }

    private static HttpServletRequest currentRequest() {
        return ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
    }

    private static MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer " + TOKEN);
    }
}
