package groupbuy.market.plus.test.unit.mall;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.mall.adapter.repository.MallAccessRepository;
import groupbuy.market.plus.domain.mall.model.entity.MallConnectionEntity;
import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallScope;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.domain.mall.service.WebhookKeyService;
import groupbuy.market.plus.domain.mall.adapter.repository.WebhookKeyRepository;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
import groupbuy.market.plus.trigger.http.MallAccessAdminController;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupPolicyVO;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupBalanceVO;
import groupbuy.market.plus.domain.trade.service.settle.SkipGroupService;
import groupbuy.market.plus.trigger.http.SkipGroupController;
import org.junit.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

public class MallAccessHttpUnitTest {

    private static final String MALL_TOKEN = "gbm_" + "A".repeat(43);
    private static final String OPS_TOKEN = "T".repeat(32);

    @Test
    public void authenticatedMallIdComesFromTheCredentialAndOpsRequiresItsOwnToken() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();

            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            MallAccessRepository repository = context.getBean(MallAccessRepository.class);
            String digest = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(MALL_TOKEN.getBytes(StandardCharsets.US_ASCII)));
            when(repository.findActiveMallIdByCredentialHash(digest)).thenReturn("mall-a").thenReturn(null);

            mvc.perform(get("/open/v1/group-buy/scope-proof").param("mallId", "mall-b")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                    .andExpect(status().isOk())
                    .andExpect(content().string("mall-a"));
            mvc.perform(get("/open/v1/group-buy/scope-proof")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("E0043"));
            mvc.perform(get("/admin/group-buy/malls").header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/admin/group-buy/malls").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"mallId":"mall-b","name":"试点商城"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.data.mallId").value("mall-b"))
                    .andExpect(jsonPath("$.data.token").isString());
            verify(repository).register(argThat(mall -> "mall-b".equals(mall.mallId()) && mall.callbackUrl() == null),
                    anyString());
        }
    }

    @Test
    public void refusesMqConfigurationOnTheExternalPlatform() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();

            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            mvc.perform(post("/admin/group-buy/malls").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"mallId":"external-mall","name":"外部商城","notifyType":"MQ",
                                     "mqExchange":"mall.events","mqRoutingKey":"external-mall.trade"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0002"));
        }
    }

    @Test
    public void internalRegistrationAndNotificationConfigurationUseSeparateOperations() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            MallAccessRepository repository = context.getBean(MallAccessRepository.class);

            var config = new MallNotificationConfigVO("MQ", null, "groupbuy.internal.mall.trade", "mall.internal-mall.#");
            var mall = new MallConnectionEntity("internal-mall", "内部商城", true, null, MallScope.INTERNAL, config, 42L);
            when(repository.findByMallId("internal-mall")).thenReturn(mall);
            when(repository.list(MallScope.INTERNAL, 42L, "", 20)).thenReturn(List.of(mall));
            when(repository.updateProfile(MallScope.INTERNAL, 42L, "internal-mall", null, config)).thenReturn(true);

            mvc.perform(post("/admin/group-buy/malls").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .header("X-Ops-Mall-Scope", "INTERNAL")
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"mallId":"internal-mall","name":"内部商城","ownerAccountId":42}
                                    """))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
            var registered = new MallConnectionEntity("internal-mall", "内部商城", true, null, MallScope.INTERNAL,
                    new MallNotificationConfigVO("HTTP", null, null, null), 42L);
            verify(repository).register(eq(registered), anyString());
            mvc.perform(put("/admin/group-buy/malls/internal-mall/notification")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .header("X-Ops-Mall-Scope", "INTERNAL").param("ownerAccountId", "42")
                            .contentType(MediaType.APPLICATION_JSON).content("{\"notifyType\":\"MQ\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
            verify(repository).updateProfile(MallScope.INTERNAL, 42L, "internal-mall", null, config);
            mvc.perform(get("/admin/group-buy/malls/internal-mall").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/admin/group-buy/malls").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .header("X-Ops-Mall-Scope", "INTERNAL").param("ownerAccountId", "42"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].scope").value("INTERNAL"))
                    .andExpect(jsonPath("$.data[0].mqRoutingKey").value("mall.internal-mall.#"))
                    .andExpect(jsonPath("$.data[0].ownerAccountId").value(42));
            mvc.perform(get("/admin/group-buy/malls/internal-mall")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .header("X-Ops-Mall-Scope", "INTERNAL").param("ownerAccountId", "43"))
                    .andExpect(status().isNotFound());
        }
    }

    @Test
    public void rotatingLegacyCredentialAcceptsOnlyTheNewCredential() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();

            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            MallAccessRepository repository = context.getBean(MallAccessRepository.class);
            AtomicReference<String> storedDigest = new AtomicReference<>(HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(MALL_TOKEN.getBytes(StandardCharsets.US_ASCII))));
            when(repository.findActiveMallIdByCredentialHash(anyString()))
                    .thenAnswer(call -> storedDigest.get().equals(call.getArgument(0)) ? "mall-a" : null);
            when(repository.rotateCredential(eq(MallScope.EXTERNAL), isNull(), eq("mall-a"), anyString()))
                    .thenAnswer(call -> {
                        storedDigest.set(call.getArgument(3));
                        return true;
                    });

            mvc.perform(get("/open/v1/group-buy/scope-proof")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                    .andExpect(status().isOk()).andExpect(content().string("mall-a"));

            String response = mvc.perform(post("/admin/group-buy/malls/mall-a/rotate-credential")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andReturn().getResponse().getContentAsString();
            String replacement = context.getBean(ObjectMapper.class).readTree(response).path("data").path("token").asText();
            assertTrue(replacement.matches("[A-Za-z0-9_-]{32}"));

            mvc.perform(get("/open/v1/group-buy/scope-proof")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + replacement))
                    .andExpect(status().isOk()).andExpect(content().string("mall-a"));
            mvc.perform(get("/open/v1/group-buy/scope-proof")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E0043"));
        }
    }

    @Test
    public void onboardingReplayReturnsAnExplicitNullTokenAndRequiresAdminCredential() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();

            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            MallAccessRepository repository = context.getBean(MallAccessRepository.class);
            String applicationId = "d1ce5d52-8225-4030-b2fd-a8201bc365a5";
            String callback = "https://mall.example.com/notify";
            when(repository.findByOnboardingId(applicationId))
                    .thenReturn(new MallConnectionEntity("mall-a", "试点商城", true, callback));
            when(repository.findByMallId("mall-a"))
                    .thenReturn(new MallConnectionEntity("mall-a", "试点商城", true, callback));
            String path = "/admin/group-buy/malls/onboarding/" + applicationId;
            String payload = """
                    {"name":"试点商城","callbackUrl":"https://mall.example.com/notify"}
                    """;

            mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isUnauthorized());
            mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.data.mallId").value("mall-a"))
                    .andExpect(content().json("{\"data\":{\"token\":null}}"));
            mvc.perform(get("/admin/group-buy/malls/mall-a").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.callbackUrl").value(callback));
        }
    }

    @Test
    public void existingTransactionPathsRequireMallCredential() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();

            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            for (String path : new String[]{"/index/calc", "/trade/lock_order", "/trade/settle_order",
                    "/trade/refund_order", "/trade/team_progress/team-1", "/trade/invite"}) {
                mvc.perform(post(path))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("E0043"));
            }
        }
    }

    @Test
    public void disabledMallWithValidCredentialOnlyReachesExistingTradePaths() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();

            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            MallAccessRepository repository = context.getBean(MallAccessRepository.class);
            String digest = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(MALL_TOKEN.getBytes(StandardCharsets.US_ASCII)));
            when(repository.findMallIdByCredentialHash(digest)).thenReturn("mall-a");
            for (String path : new String[]{"/trade/lock_order", "/trade/settle_order", "/trade/refund_order",
                    "/trade/team_progress/team-1", "/trade/refund_result"}) {
                mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                        .andExpect(status().isOk()).andExpect(content().string("mall-a"));
            }
            mvc.perform(get("/trade/orders/trade-1").header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                    .andExpect(status().isOk()).andExpect(content().string("mall-a"));
            for (String path : new String[]{"/index/calc", "/trade/invite"}) {
                mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E0043"));
            }
            mvc.perform(get("/open/v1/group-buy/scope-proof").header(HttpHeaders.AUTHORIZATION, "Bearer " + MALL_TOKEN))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E0043"));
        }
    }

    @Test
    public void separateMallWritesRequireAdminCredential() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();

            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            for (String operation : new String[]{"profile", "enabled"}) {
                mvc.perform(put("/admin/group-buy/malls/mall-a/" + operation)
                                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("E0043"));
            }

            MallAccessRepository repository = context.getBean(MallAccessRepository.class);
            when(repository.list(MallScope.EXTERNAL, null, "", 20)).thenReturn(List.of(
                    new MallConnectionEntity("mall-a", "试点商城", true, "https://mall.example.com/notify")));
            when(repository.updateProfile(MallScope.EXTERNAL, null, "mall-a", "新名称", null)).thenReturn(true);
            when(repository.updateEnabled(MallScope.EXTERNAL, null, "mall-a", false)).thenReturn(true);

            mvc.perform(get("/admin/group-buy/malls").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].mallId").value("mall-a"))
                    .andExpect(jsonPath("$.data[0].callbackUrl").doesNotExist());
            mvc.perform(put("/admin/group-buy/malls/mall-a/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"name":" 新名称 ","enabled":true}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0000"));
            mvc.perform(put("/admin/group-buy/malls/mall-a/enabled").header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"enabled":false}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0000"));
            verify(repository).updateProfile(MallScope.EXTERNAL, null, "mall-a", "新名称", null);
            verify(repository).updateEnabled(MallScope.EXTERNAL, null, "mall-a", false);
        }
    }

    @Test
    public void skipUsesTheAuthenticatedMallAndReturnsTheOriginalSettledTeam() throws Exception {
        try (AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            String path = "/trade/skip_group";
            mvc.perform(post(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path + "/balance")).andExpect(status().isUnauthorized());
            MallAccessRepository access = context.getBean(MallAccessRepository.class);
            String digest = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(MALL_TOKEN.getBytes(StandardCharsets.US_ASCII)));
            when(access.findActiveMallIdByCredentialHash(digest)).thenReturn("mall-a");
            TradeRepository repository = context.getBean(TradeRepository.class);
            SkipGroupPolicyVO policy = new SkipGroupPolicyVO(true, 3);
            when(repository.skipGroupPolicy("mall-a")).thenReturn(policy);
            when(repository.mallSkipGroupBalance("mall-a", "u", 3)).thenReturn(new SkipGroupBalanceVO(1, 2));
            LockOrderEntity order = LockOrderEntity.builder().userId("u").teamId("original").build();
            when(repository.findMallOrder(ActivityOwnerVO.merchant("mall-a", "seller"), "trade")).thenReturn(order);
            String bearer = "Bearer " + MALL_TOKEN;
            mvc.perform(get(path + "/balance").header(HttpHeaders.AUTHORIZATION, bearer).param("userId", "u"))
                    .andExpect(jsonPath("$.data.threshold").value(3))
                    .andExpect(jsonPath("$.data.available").value(1));
            for (int replay = 0; replay < 2; replay++) {
                mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer)
                                .contentType(MediaType.APPLICATION_JSON).content("""
                                        {"merchantId":"seller","userId":"u","outTradeNo":"trade"}
                                        """))
                        .andExpect(jsonPath("$.data.teamId").value("original"))
                        .andExpect(jsonPath("$.data.orderStatus").value(4));
            }
            mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, bearer)
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"merchantId":"seller","userId":"someone-else","outTradeNo":"trade"}
                                    """))
                    .andExpect(jsonPath("$.code").value("E0013"));
        }
    }

    @Test
    public void webhookGenerationRequiresAdminAndExternalScopeAndIsNeverCached() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
            var repo = context.getBean(WebhookKeyRepository.class);
            when(repo.status("mall-a")).thenReturn(new WebhookKeyRepository.Status(0, null, false, false, true, null));
            String path = "/admin/group-buy/malls/mall-a/webhook-key";
            String body = """
                    {"accountId":12,"revision":0}
                    """;
            mvc.perform(get(path).header("X-Ops-Mall-Scope", "EXTERNAL"))
                    .andExpect(jsonPath("$.code").value("E0043"));
            mvc.perform(post(path + "/generate").header("X-Ops-Mall-Scope", "INTERNAL")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(jsonPath("$.code").value("0004"));
            mvc.perform(post(path + "/generate").header("X-Ops-Mall-Scope", "EXTERNAL")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.data.version").value(1))
                    .andExpect(jsonPath("$.data.secret").isString());
            mvc.perform(get(path).header("X-Ops-Mall-Scope", "EXTERNAL")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + OPS_TOKEN))
                    .andExpect(jsonPath("$.data.secret").doesNotExist());
        }
    }

    @TestConfiguration
    @EnableWebMvc
    @Import({MallAccessAuthConfig.class, MallAccessService.class, MallAccessAdminController.class, WebhookKeyService.class, ScopeProbe.class,
            SkipGroupController.class, SkipGroupService.class})
    static class TestConfig {
        @Bean
        WebhookKeyRepository webhookKeyRepository() {
            return mock(WebhookKeyRepository.class);
        }

        @Bean
        TradeRepository tradeRepository() {
            return mock(TradeRepository.class);
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        MallAccessRepository mallAccessRepository() {
            return mock(MallAccessRepository.class);
        }

        @Bean
        ActivityAdminAuthConfig activityAdminAuthConfig(ObjectMapper mapper) {
            return new ActivityAdminAuthConfig(OPS_TOKEN, mapper);
        }
    }

    @RequestMapping
    @ResponseBody
    static class ScopeProbe {
        @org.springframework.web.bind.annotation.PostMapping({"/index/calc", "/trade/lock_order",
                "/trade/settle_order", "/trade/refund_order", "/trade/team_progress/{teamId}", "/trade/invite",
                "/trade/refund_result"})
        String transactionProbe(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId) {
            return mallId;
        }

        @GetMapping({"/open/v1/group-buy/scope-proof", "/trade/orders/{outTradeNo}"})
        String scope(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId) {
            return mallId;
        }
    }
}
