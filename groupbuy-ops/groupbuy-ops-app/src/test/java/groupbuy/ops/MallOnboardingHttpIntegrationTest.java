package groupbuy.ops;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 从正常 HTTP 入口验证商城申请及运营审核。 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ops-onboarding;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/migration/2026-12-04-1-ops-system.sql,"
                + "classpath:db/migration/2026-12-04-2-ops-parameter-config.sql,"
                + "classpath:db/migration/2026-12-07-1-mall-onboarding.sql,"
                + "classpath:db/migration/2026-12-07-3-ops-platform-permissions.sql,"
                + "classpath:db/migration/2026-12-08-1-mall-onboarding-restore.sql,"
                + "classpath:db/migration/2026-12-09-1-platform-login-identity.sql,"
                + "classpath:db/migration/2026-12-24-1-ops-internal-platform-access.sql,"
                + "classpath:db/migration/2026-12-24-2-ops-internal-developer.sql",
        "spring.sql.init.data-locations=classpath:db/migration/2026-12-19-1-developer-mall-application.sql",
        "groupbuy.ops.merchant-service-token=merchant-service-onboarding-test-only",
        "groupbuy.ops.bootstrap.username=onboarding-test-admin",
        "groupbuy.ops.bootstrap.password=onboarding-admin-test-pass"
})
@Import(SystemHttpIntegrationTest.InMemorySessions.class)
class MallOnboardingHttpIntegrationTest {
    private static final String MERCHANT = "/internal/merchant/v1/onboarding/applications";
    private static final String MANAGED = "/ops/api/v1/config/malls";
    private static final String OPS = "/ops/api/v1/onboarding/applications";
    private static final String APPLICATION = """
            {"name":"团一团测试商城","callbackUrl":"https://mall.example.test/onboarding",
             "contactName":"联系人","contactInfo":"team@example.test"}
            """;

    private static final String CORE_TOKEN = "core-admin-onboarding-test-only-token";
    private static final ObjectMapper CORE_MAPPER = new ObjectMapper();
    private static final AtomicLong INTERNAL_OWNER = new AtomicLong();
    private static final AtomicLong CORE_MALL_IDS = new AtomicLong(7_000_000_000L);
    private static final Map<String, JsonNode> REGISTRATIONS = new ConcurrentHashMap<>();
    private static final List<String> MANAGED_CORE_REQUESTS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<String> DCC_CORE_WRITES = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final HttpServer CORE = startCore();

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void coreProperties(DynamicPropertyRegistry registry) {
        registry.add("groupbuy.ops.core.base-url", () -> "http://127.0.0.1:" + CORE.getAddress().getPort());
        registry.add("groupbuy.ops.core.admin-token", () -> CORE_TOKEN);
        registry.add("groupbuy.shop.sso.verification.allowed-urls", () -> "https://service.example.test/authorize");
        registry.add("groupbuy.mall.shop-directory.allowed-urls", () -> "https://service.example.test/directory");
        registry.add("groupbuy.mall.customer-profile.allowed-urls", () -> "internal-services=https://service.example.test/profile");
        registry.add("groupbuy.shop.sku.allowed-urls",
                () -> "https://service.example.test/sku/search,https://service.example.test/sku/verify");
        String key = java.util.Base64.getEncoder().encodeToString(new byte[32]);
        registry.add("groupbuy.shop.sso.verification.encryption-key", () -> key);
        registry.add("groupbuy.mall.shop-directory.encryption-key", () -> key);
        registry.add("groupbuy.mall.customer-profile.encryption-key", () -> key);
        registry.add("groupbuy.shop.sku.encryption-key", () -> key);
    }

    @AfterAll
    static void stopCore() {
        CORE.stop(0);
    }

    @Test
    void applicantSubmissionIsIdempotentAndScopedToTheTrustedActor() throws Exception {
        mvc.perform(post(MERCHANT).contentType(APPLICATION_JSON).content("{invalid"))
                .andExpect(status().isUnauthorized());
        var first = data(submit("applicant-1", "submission-1", APPLICATION));
        long id = first.path("id").asLong();
        assertThat(id).isPositive();
        assertThat(first.path("mallId").isNull()).isTrue();
        assertThat(first.path("version").isIntegralNumber()).isTrue();
        assertThat(data(submit("applicant-1", "submission-1", APPLICATION)).path("id").asLong()).isEqualTo(id);
        mvc.perform(merchant(post(MERCHANT), "applicant-1").header("Idempotency-Key", "submission-1")
                        .contentType(APPLICATION_JSON).content(APPLICATION.replace("团一团测试商城", "变更的商城")))
                .andExpect(status().isConflict());
        mvc.perform(merchant(get(MERCHANT + "/{id}", id), "applicant-2")).andExpect(status().isNotFound());
        mvc.perform(merchant(get(MERCHANT), "applicant-2")).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void newlyIssuedAccountIdDoesNotGrantAccessToAnyLegacyApplication() throws Exception {
        String actor = "77";
        String legacyRegistration = "c6106e0c-e6bb-432a-84e8-b5ade0670463";
        jdbc.update("""
                INSERT INTO ops_mall_application (registration_id, applicant_id, mall_id, name, callback_url,
                    contact_name, contact_info, status, created_at, updated_at)
                VALUES (?, ?, 'legacy-mall', '历史商城', 'https://legacy.example.test', '历史联系人',
                    'legacy@example.test', 'REJECTED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, legacyRegistration, actor);
        long historicalId = jdbc.queryForObject("SELECT id FROM ops_mall_application WHERE registration_id = ?", Long.class,
                legacyRegistration);
        mvc.perform(merchant(get(MERCHANT + "/{id}", historicalId), actor)).andExpect(status().isNotFound());
        mvc.perform(merchant(get(MERCHANT), actor)).andExpect(jsonPath("$.data.length()").value(0));
        changeApplicant(actor, historicalId, "resubmit", withVersion(APPLICATION, 0)).andExpect(status().isNotFound());
        var fresh = data(submit(actor, "fresh-submission-for-same-number", APPLICATION));
        assertThat(fresh.path("id").asLong()).isNotEqualTo(historicalId);
        mvc.perform(merchant(get(MERCHANT), actor)).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(fresh.path("id").asLong()));
        assertThat(detail(admin(), historicalId).path("mallId").asText()).isEqualTo("legacy-mall");
    }

    @Test
    void reviewVersionProtectsTheRegistrationDecision() throws Exception {
        long id = data(submit("applicant-3", "submission-2", APPLICATION)).path("id").asLong();
        String admin = admin();
        long version = data(mvc.perform(get(OPS + "/{id}", id).header("Authorization", admin))
                .andExpect(status().isOk())).path("version").asLong();
        var rejected = data(operation(admin, id, "reject", "{\"version\":" + version + ",\"reason\":\"补齐资料\"}")
                .andExpect(status().isOk()));
        operation(admin, id, "approve", "{\"version\":" + rejected.path("version").asLong() + "}")
                .andExpect(status().isConflict());
        changeApplicant("applicant-3", id, "resubmit", APPLICATION).andExpect(status().isBadRequest());
        changeApplicant("applicant-3", id, "resubmit", withVersion(APPLICATION, version))
                .andExpect(status().isConflict());
        var again = data(changeApplicant("applicant-3", id, "resubmit", withVersion(APPLICATION, rejected))
                .andExpect(status().isOk()));
        assertThat(again.path("id").asLong()).isEqualTo(id);
        assertThat(jdbc.queryForObject("SELECT reason FROM ops_mall_application_review WHERE application_id = ?", String.class, id))
                .isEqualTo("补齐资料");
        operation(admin, id, "approve", "{\"version\":" + version + "}").andExpect(status().isConflict());
        var approved = data(operation(admin, id, "approve",
                "{\"version\":" + (rejected.path("version").asLong() + 1) + "}").andExpect(status().isOk()));
        assertThat(approved.path("mallId").asText()).matches("[1-9][0-9]{9}");
        assertThat(approved.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(approved.path("token").isMissingNode()).isTrue();
        assertThat(detail(admin, id).path("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    void concurrentFirstSubmissionsShareOneApplication() throws Exception {
        var workers = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Long>> requests = new ArrayList<>();
            for (int attempt = 0; attempt < 4; attempt++) {
                requests.add(() -> data(submit("applicant-4", "concurrent-submit", APPLICATION)).path("id").asLong());
            }
            var ids = new HashSet<Long>();
            for (var reply : workers.invokeAll(requests)) {
                ids.add(reply.get());
            }
            assertThat(ids).hasSize(1);
            mvc.perform(merchant(get(MERCHANT), "applicant-4")).andExpect(jsonPath("$.data.length()").value(1));
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void concurrentApprovalsCreateOneRegistrationAndOneReviewDecision() throws Exception {
        long id = data(submit("applicant-race", "review-race", APPLICATION)).path("id").asLong();
        String admin = admin();
        String reviewVersion = version(detail(admin, id));
        var workers = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> review = () -> operation(admin, id, "approve", reviewVersion)
                    .andReturn().getResponse().getStatus();
            for (var approval : workers.invokeAll(List.of(review, review))) {
                assertThat(approval.get()).isIn(200, 409);
            }
            JsonNode approved = detail(admin, id);
            assertThat(approved.path("status").asText()).isEqualTo("ACTIVE");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_mall_application_review WHERE application_id = ?",
                    Integer.class, id)).isEqualTo(1);
            assertThat(REGISTRATIONS.values().stream()
                    .filter(payload -> payload.path("mallId").asText().equals(approved.path("mallId").asText())))
                    .hasSize(1);
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void coreSuccessFollowedByLostResponseReplaysTheSameRegistration() throws Exception {
        String applicant = "applicant-replay";
        long id = data(submit(applicant, "uncertain-open", APPLICATION.replace("/onboarding", "/timeout"))).path("id").asLong();
        String admin = admin();
        JsonNode original = detail(admin, id);
        operation(admin, id, "approve", version(original)).andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("E1007"));
        JsonNode pending = detail(admin, id);
        assertThat(pending.path("status").asText()).isEqualTo("PENDING_ACTIVATION");
        assertThat(pending.path("mallId").isNull()).isTrue();
        String registrationId = jdbc.queryForObject("SELECT registration_id FROM ops_mall_application WHERE id = ?", String.class, id);
        String registeredMallId = REGISTRATIONS.get(registrationId).path("mallId").asText();
        operation(admin, id, "approve", version(original)).andExpect(status().isConflict());
        operation(admin, id, "approve", version(pending)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mallId").value(registeredMallId))
                .andExpect(jsonPath("$.data.token").doesNotExist());
        mvc.perform(merchant(get(MERCHANT + "/{id}", id), applicant)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPENED"))
                .andExpect(jsonPath("$.data.openingPending").value(false));
        assertThat(REGISTRATIONS.values().stream()
                .filter(payload -> payload.path("mallId").asText().equals(registeredMallId)))
                .hasSize(1);
    }

    @Test
    void operatorCanReviewAndRegisterButCannotReceiveACredential() throws Exception {
        String admin = admin();
        String operatorPayload = """
                {"username":"review-operator","displayName":"运营","password":"operator-test-password","roles":["OPERATOR"]}
                """;
        mvc.perform(post("/ops/api/v1/system/users").header("Authorization", admin)
                .contentType(APPLICATION_JSON).content(operatorPayload)).andExpect(status().isOk());
        String operator = "Bearer " + data(mvc.perform(post("/ops/api/v1/auth/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"review-operator\",\"password\":\"operator-test-password\"}"))
                .andExpect(status().isOk())).path("token").asText();
        long id = data(submit("applicant-open", "open", APPLICATION)).path("id").asLong();
        operation(operator, id, "approve", version(detail(operator, id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.token").doesNotExist());
    }

    @Test
    void historicalApprovedApplicationRegistersTheOriginalMallNumberAndCallback() throws Exception {
        String registration = "e99e07b4-97d6-417a-8baa-c252d6edf59e";
        jdbc.update("""
                INSERT INTO ops_mall_application (registration_id, applicant_id, mall_id, name, callback_url,
                    contact_name, contact_info, status, created_at, updated_at)
                VALUES (?, 'old-applicant', 'historic-mall', '历史商城', 'https://legacy.example.test/shop-review',
                    '历史联系人', 'legacy@example.test', 'PENDING_OPEN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, registration);
        long id = jdbc.queryForObject("SELECT id FROM ops_mall_application WHERE registration_id = ?", Long.class,
                registration);
        String admin = admin();
        JsonNode original = detail(admin, id);
        assertThat(original.path("status").asText()).isEqualTo("PENDING_ACTIVATION");
        operation(admin, id, "approve", version(original)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mallId").value("historic-mall"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        assertThat(REGISTRATIONS.get(registration).path("callbackUrl").asText())
                .isEqualTo("https://legacy.example.test/shop-review");
    }

    @Test
    void occupiedMallNumberKeepsTheOriginalApplicationAvailableForReconciliation() throws Exception {
        long id = data(submit("applicant-conflict", "conflict", APPLICATION.replace("/onboarding", "/conflict"))).path("id").asLong();
        jdbc.update("UPDATE ops_mall_application SET mall_id = 'legacy-conflict' WHERE id = ?", id);
        String admin = admin();
        operation(admin, id, "approve", version(detail(admin, id))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E1008"));
        JsonNode pending = detail(admin, id);
        assertThat(pending.path("status").asText()).isEqualTo("PENDING_ACTIVATION");
        assertThat(pending.path("mallId").asText()).isEqualTo("legacy-conflict");
    }

    @Test
    void failedApprovalAuditRollsBackApplicationAndReviewHistory() throws Exception {
        long id = data(submit("applicant-review-rollback", "review-rollback", APPLICATION)).path("id").asLong();
        String admin = admin();
        JsonNode original = detail(admin, id);
        jdbc.execute("ALTER TABLE ops_audit_log ADD CONSTRAINT reject_test_approve CHECK "
                + "(action <> 'APPROVE_MALL_APPLICATION' OR target <> '" + id + "')");
        try {
            operation(admin, id, "approve", version(original)).andExpect(status().isInternalServerError());
        } finally {
            jdbc.execute("ALTER TABLE ops_audit_log DROP CONSTRAINT reject_test_approve");
        }

        JsonNode pending = detail(admin, id);
        assertThat(pending.path("status").asText()).isEqualTo("PENDING_REVIEW");
        assertThat(pending.path("version").asLong()).isEqualTo(original.path("version").asLong());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_mall_application_review WHERE application_id = ?",
                Integer.class, id)).isZero();
        operation(admin, id, "approve", version(original)).andExpect(status().isOk());
    }

    @Test
    void successfulCoreWriteCanBeReplayedAfterLocalTransactionFails() throws Exception {
        long id = data(submit("applicant-local-fail", "local-fail", APPLICATION)).path("id").asLong();
        String admin = admin();
        JsonNode original = detail(admin, id);
        jdbc.execute("ALTER TABLE ops_audit_log ADD CONSTRAINT reject_test_open CHECK "
                + "(action <> 'ACTIVATE_MALL_APPLICATION' OR target <> '" + id + "' OR outcome <> 'SUCCESS')");
        try {
            operation(admin, id, "approve", version(original)).andExpect(status().isGatewayTimeout());
        } finally {
            jdbc.execute("ALTER TABLE ops_audit_log DROP CONSTRAINT reject_test_open");
        }
        JsonNode pending = detail(admin, id);
        assertThat(pending.path("openingPending").asBoolean()).isTrue();
        assertThat(pending.path("status").asText()).isEqualTo("PENDING_ACTIVATION");
        operation(admin, id, "approve", version(pending)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").doesNotExist());
        assertThat(detail(admin, id).path("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    void onlySuperAdminCanChangeAccessOrCredentialsAndProfilesSendOnlyTheName() throws Exception {
        String admin = admin();
        for (String role : List.of("OPERATOR", "DEVELOPER")) {
            String username = "managed-" + role.toLowerCase(java.util.Locale.ROOT);
            mvc.perform(post("/ops/api/v1/system/users").header("Authorization", admin)
                            .contentType(APPLICATION_JSON).content("""
                            {"username":"%s","displayName":"测试人员","password":"managed-password","roles":["%s"]}
                            """.formatted(username, role)))
                    .andExpect(status().isOk());
            JsonNode login = data(mvc.perform(post("/ops/api/v1/auth/login").contentType(APPLICATION_JSON)
                            .content("""
                                    {"username":"%s","password":"managed-password"}
                                    """.formatted(username)))
                    .andExpect(status().isOk()));
            assertThat(login.path("user").path("permissionCodes").toString()).contains("config:mall:list", "config:mall:update")
                    .doesNotContain("config:mall:enable", "config:mall:rotate-credential");
            String bearer = "Bearer " + login.path("token").asText();
            mvc.perform(get(MANAGED).header("Authorization", bearer))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].mallId").value("managed-mall"))
                    .andExpect(jsonPath("$.data[0].callbackUrl").doesNotExist());
            mvc.perform(put(MANAGED + "/managed-mall/profile").header("Authorization", bearer)
                            .contentType(APPLICATION_JSON).content("""
                                    {"name":"新名称","enabled":false,"callbackUrl":"https://ignored.example.com"}
                                    """))
                    .andExpect(status().isOk());
            mvc.perform(put(MANAGED + "/managed-mall/enabled").header("Authorization", bearer)
                            .contentType(APPLICATION_JSON).content("{\"enabled\":false}"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(MANAGED + "/managed-mall/rotate-credential").header("Authorization", bearer))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(MANAGED).header("Authorization", admin).contentType(APPLICATION_JSON)
                        .content("{\"mallId\":\"managed-mall\",\"name\":\"新商城\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.token").value("first-test-token"));
        mvc.perform(put(MANAGED + "/managed-mall/enabled").header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk());
        mvc.perform(post(MANAGED + "/managed-mall/rotate-credential").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.token").value("replacement-test-token"));
        assertThat(MANAGED_CORE_REQUESTS).containsExactly(
                "GET /admin/group-buy/malls ",
                "PUT /admin/group-buy/malls/managed-mall/profile {\"name\":\"新名称\"}",
                "GET /admin/group-buy/malls ",
                "PUT /admin/group-buy/malls/managed-mall/profile {\"name\":\"新名称\"}",
                "POST /admin/group-buy/malls {\"mallId\":\"managed-mall\",\"name\":\"新商城\"}",
                "PUT /admin/group-buy/malls/managed-mall/enabled {\"enabled\":false}",
                "POST /admin/group-buy/malls/managed-mall/rotate-credential ");
    }

    @Test
    void internalMallRegistrationBindsAnEnabledDeveloperAndRestrictsTheirAccess() throws Exception {
        String noOwner = """
                {"mallId":"internal-test-mall","name":"内部商城","notifyType":"MQ"}
                """;
        String external = admin();
        mvc.perform(post(MANAGED).header("Authorization", external)
                        .header("X-Ops-Mall-Scope", "INTERNAL").contentType(APPLICATION_JSON).content(noOwner))
                .andExpect(status().isBadRequest());
        mvc.perform(get(MANAGED + "/internal-developers").header("Authorization", external))
                .andExpect(status().isForbidden());

        String internal = internalLogin("onboarding-test-admin", "onboarding-admin-test-pass");
        mvc.perform(post(MANAGED).header("Authorization", internal).header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content(noOwner))
                .andExpect(status().isBadRequest());
        long owner = data(mvc.perform(post("/ops/api/v1/system/users").header("Authorization", internal)
                        .header("X-Ops-Platform", "INTERNAL").contentType(APPLICATION_JSON).content("""
                                {"username":"internal-test-owner","displayName":"联调负责人",
                                 "password":"owner-password","roles":["INTERNAL_DEVELOPER"]}
                                """)).andExpect(status().isOk())).path("id").asLong();
        mvc.perform(get(MANAGED + "/internal-developers").param("query", "负责人")
                        .header("Authorization", internal).header("X-Ops-Platform", "INTERNAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value((int) owner))
                .andExpect(jsonPath("$.data[0].username").value("internal-test-owner"));
        String request = """
                {"mallId":"internal-test-mall","name":"内部商城","ownerAccountId":%d}
                """;
        mvc.perform(post(MANAGED).header("Authorization", internal).header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content(request.formatted(Long.MAX_VALUE)))
                .andExpect(status().isBadRequest());
        mvc.perform(post(MANAGED).header("Authorization", internal).header("X-Ops-Platform", "INTERNAL")
                        .header("X-Ops-Mall-Scope", "EXTERNAL").contentType(APPLICATION_JSON).content(request.formatted(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.mallId").value("internal-test-mall"));
        assertThat(INTERNAL_OWNER.get()).isEqualTo(owner);
        mvc.perform(post(MANAGED).header("Authorization", internal).header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content("""
                                {"mallId":"another-internal-mall","name":"越步配置","ownerAccountId":%d,"notifyType":"MQ"}
                                """.formatted(owner)))
                .andExpect(status().isBadRequest());

        String developer = internalLogin("internal-test-owner", "owner-password");
        mvc.perform(get(MANAGED).param("ownerAccountId", Long.toString(owner + 1))
                        .header("Authorization", developer).header("X-Ops-Platform", "INTERNAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].scope").value("INTERNAL"))
                .andExpect(jsonPath("$.data[0].ownerAccountId").value((int) owner))
                .andExpect(jsonPath("$.data[0].notifyType").value("MQ"))
                .andExpect(jsonPath("$.data[0].mqRoutingKey").value("mall.internal-test-mall.#"));
        mvc.perform(get(MANAGED + "/internal-test-mall").param("ownerAccountId", Long.toString(owner + 1))
                        .header("Authorization", developer).header("X-Ops-Platform", "INTERNAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.callbackUrl").value("https://trade.example.test/notify"))
                .andExpect(jsonPath("$.data.ownerAccountId").value((int) owner));
        mvc.perform(get(MANAGED + "/other-internal-mall")
                        .header("Authorization", developer).header("X-Ops-Platform", "INTERNAL"))
                .andExpect(status().isNotFound());
        mvc.perform(put(MANAGED + "/internal-test-mall/profile")
                        .header("Authorization", developer).header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content("""
                                {"name":"负责人维护资料"}
                                """))
                .andExpect(status().isOk());
        mvc.perform(put(MANAGED + "/internal-test-mall/notification")
                        .header("Authorization", developer).header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content("{\"notifyType\":\"MQ\"}"))
                .andExpect(status().isOk());
        mvc.perform(put(MANAGED + "/other-internal-mall/notification")
                        .header("Authorization", developer).header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content("""
                                {"notifyType":"MQ"}
                                """))
                .andExpect(status().isNotFound());
        mvc.perform(put(MANAGED + "/internal-test-mall/enabled")
                        .header("Authorization", developer).header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalOwnerCanManageMallServiceSettingsWithExistingCredentialRules() throws Exception {
        String internal = internalLogin("onboarding-test-admin", "onboarding-admin-test-pass");
        long owner = data(mvc.perform(post("/ops/api/v1/system/users").header("Authorization", internal)
                        .header("X-Ops-Platform", "INTERNAL").contentType(APPLICATION_JSON).content("""
                                {"username":"internal-service-owner","displayName":"内部接入工程师",
                                 "password":"owner-password","roles":["INTERNAL_DEVELOPER"]}
                                """)).andExpect(status().isOk())).path("id").asLong();
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS group_buy_mall (
                    mall_id VARCHAR(32) PRIMARY KEY, mall_scope VARCHAR(8) NOT NULL, owner_account_id BIGINT)
                """);
        jdbc.update("INSERT INTO group_buy_mall (mall_id, mall_scope, owner_account_id) VALUES (?, 'INTERNAL', ?)",
                "internal-services", owner);
        jdbc.update("INSERT INTO group_buy_mall (mall_id, mall_scope, owner_account_id) VALUES (?, 'INTERNAL', ?)",
                "unowned-services", owner + 1);
        jdbc.update("INSERT INTO group_buy_mall (mall_id, mall_scope, owner_account_id) VALUES (?, 'EXTERNAL', NULL)",
                "external-services");
        jdbc.execute("CREATE TABLE ops_mall_bearer_policy (mall_id VARCHAR(32) PRIMARY KEY, global_enabled BOOLEAN)");
        jdbc.execute("""
                CREATE TABLE ops_mall_sku_service (mall_id VARCHAR(32) PRIMARY KEY,
                    search_url VARCHAR(1024), verify_url VARCHAR(1024), credential_ciphertext VARBINARY(640),
                    search_credential_ciphertext VARBINARY(640), verify_credential_ciphertext VARBINARY(640),
                    search_bearer_enabled BOOLEAN DEFAULT FALSE, verify_bearer_enabled BOOLEAN DEFAULT FALSE,
                    search_credential_legacy BOOLEAN DEFAULT FALSE, verify_credential_legacy BOOLEAN DEFAULT FALSE,
                    legacy_search_url VARCHAR(1024), legacy_verify_url VARCHAR(1024),
                    legacy_shared_mode BOOLEAN DEFAULT FALSE)
                """);
        for (var endpoint : Map.of(
                "ops_shop_authorization_configuration", "verification_url",
                "ops_mall_shop_directory_configuration", "directory_url",
                "ops_mall_customer_profile_configuration", "profile_url").entrySet()) {
            jdbc.execute("CREATE TABLE " + endpoint.getKey() + " (mall_id VARCHAR(32) PRIMARY KEY, "
                    + endpoint.getValue() + " VARCHAR(1024), credential_ciphertext VARBINARY(1024), bearer_enabled BOOLEAN)");
        }

        String developer = internalLogin("internal-service-owner", "owner-password");
        String mall = MANAGED + "/internal-services";
        String global = mall + "/bearer-policy";
        mvc.perform(get(global).header("Authorization", admin())).andExpect(status().isForbidden());
        mvc.perform(internalRequest(get(MANAGED + "/external-services/bearer-policy"), internal))
                .andExpect(status().isNotFound());
        mvc.perform(internalRequest(get(MANAGED + "/unowned-services/customer-profile-service")
                        .param("ownerAccountId", Long.toString(owner + 1)), developer))
                .andExpect(status().isNotFound());
        mvc.perform(internalRequest(put(MANAGED + "/unowned-services/bearer-policy"), developer)
                        .content("{\"globalEnabled\":false}"))
                .andExpect(status().isNotFound());

        String auth = mall + "/shop-authorization";
        mvc.perform(internalRequest(get(global), developer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.globalEnabled").value(false));
        mvc.perform(internalRequest(put(auth), developer)
                        .content("{\"verificationUrl\":\"https://unapproved.example.test/authorize\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(internalRequest(put(auth), developer)
                        .content("{\"verificationUrl\":\"https://service.example.test/authorize\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.credentialConfigured").value(false));
        mvc.perform(internalRequest(put(global), developer).content("{\"globalEnabled\":true}"))
                .andExpect(status().isBadRequest());
        String token = "fixture-credential-for-service-configuration";
        for (var endpoint : Map.of(
                "shop-authorization", List.of("verificationUrl", "authorize"),
                "shop-directory", List.of("directoryUrl", "directory"),
                "customer-profile-service", List.of("profileUrl", "profile")).entrySet()) {
            String path = mall + "/" + endpoint.getKey();
            String address = "https://service.example.test/" + endpoint.getValue().get(1);
            mvc.perform(internalRequest(put(path), developer).content(mapper.writeValueAsBytes(Map.of(
                            endpoint.getValue().get(0), address, "credential", token, "bearerEnabled", true))))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
            mvc.perform(internalRequest(get(path), developer)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data." + endpoint.getValue().get(0)).value(address))
                    .andExpect(jsonPath("$.data.credentialConfigured").value(true))
                    .andExpect(jsonPath("$.data.bearerEnabled").value(true))
                    .andExpect(jsonPath("$.data.credential").doesNotExist());
        }
        String sku = mall + "/sku-service";
        mvc.perform(internalRequest(put(sku), developer).content(mapper.writeValueAsBytes(Map.of(
                        "searchUrl", "https://service.example.test/sku/search",
                        "verifyUrl", "https://service.example.test/sku/verify",
                        "searchCredential", token, "verifyCredential", token,
                        "searchBearerEnabled", true, "verifyBearerEnabled", false))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.searchCredentialConfigured").value(true))
                .andExpect(jsonPath("$.data.verifyCredentialConfigured").value(true))
                .andExpect(jsonPath("$.data.verifyBearerEnabled").value(false));
        mvc.perform(internalRequest(get(sku), developer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verifyUrl").value("https://service.example.test/sku/verify"))
                .andExpect(jsonPath("$.data.searchBearerEnabled").value(true))
                .andExpect(jsonPath("$.data.searchCredential").doesNotExist());
        mvc.perform(internalRequest(put(global), developer).content("{\"globalEnabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.globalEnabled").value(true));
    }

    private MockHttpServletRequestBuilder internalRequest(MockHttpServletRequestBuilder request, String token) {
        return request.header("X-Ops-Platform", "INTERNAL").header("Authorization", token)
                .contentType(APPLICATION_JSON);
    }

    private String internalLogin(String username, String password) throws Exception {
        JsonNode result = data(mvc.perform(post("/ops/api/v1/auth/login").header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(Map.of(
                                "username", username, "password", password)))).andExpect(status().isOk()));
        return "Bearer " + result.path("token").asText();
    }

    @Test
    void platformOperationsCannotManageMallGameplay() throws Exception {
        var operator = createManagedUser("gameplay-operator", "OPERATOR");
        String operatorToken = "Bearer " + operator.path("token").asText();
        String path = MANAGED + "/gameplay-mall/gameplay";
        mvc.perform(get(path).header("Authorization", operatorToken)).andExpect(status().isNotFound());
        mvc.perform(put(path).header("Authorization", operatorToken).contentType(APPLICATION_JSON)
                        .content("{\"allowedPlayTypes\":[]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void activityEnforcementUsesPlatformOperatorSession() throws Exception {
        jdbc.update("""
                INSERT INTO ops_permission (code, parent_code, label, permission_kind, sort_order)
                VALUES ('activity:enforcement', NULL, '活动监管', 'MENU', 100)
                """);
        jdbc.update("""
                INSERT INTO ops_role_permission (role_code, permission_code)
                VALUES ('OPERATOR', 'activity:enforcement')
                """);
        String path = "/ops/api/v1/activity-enforcement";
        String body = """
                {"type":"DAILY","id":"direct-71","mallId":"managed-mall","merchantId":"shop-a","reason":"违规"}
                """;
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(post(path + "/takedowns").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        var developer = createManagedUser("enforcement-developer", "DEVELOPER");
        String developerToken = "Bearer " + developer.path("token").asText();
        mvc.perform(get(path).header("Authorization", developerToken)).andExpect(status().isForbidden());
        mvc.perform(post(path + "/takedowns").header("Authorization", developerToken)
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isForbidden());

        var operator = createManagedUser("enforcement-operator", "OPERATOR");
        assertThat(operator.path("user").path("permissionCodes").toString()).contains("activity:enforcement");
        mvc.perform(get(path).param("size", "0").header("Authorization", "Bearer " + operator.path("token").asText()))
                .andExpect(status().isBadRequest());
    }

    private JsonNode createManagedUser(String username, String role) throws Exception {
        mvc.perform(post("/ops/api/v1/system/users").header("Authorization", admin())
                        .contentType(APPLICATION_JSON).content("""
                                {"username":"%s","displayName":"玩法测试人员","password":"gameplay-password","roles":["%s"]}
                                """.formatted(username, role))).andExpect(status().isOk());
        return data(mvc.perform(post("/ops/api/v1/auth/login").contentType(APPLICATION_JSON).content("""
                        {"username":"%s","password":"gameplay-password"}
                        """.formatted(username))).andExpect(status().isOk()));
    }

    @Test
    void dccIsReadOnlyForOperatorsAndDevelopersAndWritableForSuperAdmin() throws Exception {
        String admin = admin();
        String path = "/ops/api/v1/config/dcc";
        String window = path + "/paymentReportWindowSeconds";
        for (String role : List.of("OPERATOR", "DEVELOPER")) {
            String username = "dcc-" + role.toLowerCase(java.util.Locale.ROOT);
            mvc.perform(post("/ops/api/v1/system/users").header("Authorization", admin)
                            .contentType(APPLICATION_JSON).content("""
                                    {"username":"%s","displayName":"参数读取","password":"dcc-test-password","roles":["%s"]}
                                    """.formatted(username, role)))
                    .andExpect(status().isOk());
            JsonNode login = data(mvc.perform(post("/ops/api/v1/auth/login").contentType(APPLICATION_JSON)
                            .content("""
                                    {"username":"%s","password":"dcc-test-password"}
                                    """.formatted(username)))
                    .andExpect(status().isOk()));
            assertThat(login.path("user").path("permissionCodes").toString())
                    .contains("config:dcc:list").doesNotContain("config:dcc:update");
            assertThat(login.path("user").path("menus").toString()).contains("config:dcc");
            String session = "Bearer " + login.path("token").asText();
            mvc.perform(get(path).header("Authorization", session))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].key").value("paymentReportWindowSeconds"))
                    .andExpect(jsonPath("$.data[0].value").value("300"));
            mvc.perform(put(window).header("Authorization", session)
                            .contentType(APPLICATION_JSON).content("{\"value\":\"450\"}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(put(window).header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("{\"value\":\"450\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.value").value("450"));
        mvc.perform(put(window).header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("{\"value\":\"3601\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(window).header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("{\"value\":\"451\"}"))
                .andExpect(status().isGatewayTimeout()).andExpect(jsonPath("$.code").value("E1007"));
        mvc.perform(put(path + "/scBlack").header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("{\"value\":\"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.value").value(""));
        assertThat(DCC_CORE_WRITES).containsExactly("paymentReportWindowSeconds=450",
                "paymentReportWindowSeconds=3601", "paymentReportWindowSeconds=451", "scBlack=");
        assertThat(jdbc.queryForList("""
                SELECT outcome FROM ops_audit_log WHERE action = 'UPDATE_DCC_PARAMETER' ORDER BY id
                """, String.class)).containsExactly(
                "STARTED", "SUCCESS", "STARTED", "FAILED", "STARTED", "UNKNOWN", "STARTED", "SUCCESS");
    }

    private JsonNode detail(String session, long id) throws Exception {
        return data(mvc.perform(get(OPS + "/{id}", id).header("Authorization", session)).andExpect(status().isOk()));
    }

    private String version(JsonNode application) {
        return "{\"version\":" + application.path("version").asLong() + "}";
    }

    private static HttpServer startCore() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/admin/group-buy/malls/onboarding/", MallOnboardingHttpIntegrationTest::registerCore);
            server.createContext("/admin/group-buy/malls", MallOnboardingHttpIntegrationTest::manageCore);
            server.createContext("/admin/group-buy/dcc/config", MallOnboardingHttpIntegrationTest::manageDcc);
            server.start();
            return server;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static void manageDcc(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!("Bearer " + CORE_TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }
            if ("GET".equals(exchange.getRequestMethod())) {
                respond(exchange, """
                        {"code":"0000","data":[{"key":"paymentReportWindowSeconds","value":"300"}]}
                        """);
                return;
            }
            String key = exchange.getRequestURI().getPath().substring("/admin/group-buy/dcc/config/".length());
            String value = CORE_MAPPER.readTree(exchange.getRequestBody()).path("value").textValue();
            DCC_CORE_WRITES.add(key + "=" + value);
            if ("3601".equals(value)) {
                respond(exchange, "{\"code\":\"0002\"}");
            } else if ("451".equals(value)) {
                respond(exchange, "{\"code\":\"E0053\"}");
            } else {
                respond(exchange, CORE_MAPPER.writeValueAsString(java.util.Map.of("code", "0000", "data",
                        java.util.Map.of("key", key, "value", value))));
            }
        }
    }

    private static void manageCore(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!("Bearer " + CORE_TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if ("INTERNAL".equals(exchange.getRequestHeaders().getFirst("X-Ops-Mall-Scope"))) {
                String query = exchange.getRequestURI().getQuery();
                if ("POST".equals(method)) {
                    var request = CORE_MAPPER.readTree(body);
                    long owner = request.path("ownerAccountId").asLong();
                    if (owner <= 0 || request.has("notifyType") || request.has("callbackUrl")
                            || request.has("mqExchange") || request.has("mqRoutingKey")) {
                        exchange.sendResponseHeaders(400, -1);
                        return;
                    }
                    INTERNAL_OWNER.set(owner);
                    respond(exchange, """
                            {"code":"0000","data":{"mallId":"internal-test-mall","token":"internal-test-credential"}}
                            """);
                } else if ("GET".equals(method) && query != null
                        && query.endsWith("&ownerAccountId=" + INTERNAL_OWNER.get())) {
                    respond(exchange, """
                            {"code":"0000","data":[{"mallId":"internal-test-mall","name":"内部商城",
                            "enabled":true,"scope":"INTERNAL","notifyType":"MQ","ownerAccountId":%d,
                            "mqExchange":"mall.exchange","mqRoutingKey":"mall.internal-test-mall.#"}]}
                            """.formatted(INTERNAL_OWNER.get()));
                } else if ("GET".equals(method) && ("ownerAccountId=" + INTERNAL_OWNER.get()).equals(query)
                        && path.endsWith("/internal-test-mall")) {
                    respond(exchange, """
                            {"code":"0000","data":{"mallId":"internal-test-mall","name":"内部商城",
                            "enabled":true,"scope":"INTERNAL","notifyType":"HTTP","ownerAccountId":%d,
                            "callbackUrl":"https://onboarding.example.test/verify",
                            "tradeCallbackUrl":"https://trade.example.test/notify"}}
                            """.formatted(INTERNAL_OWNER.get()));
                } else if ("PUT".equals(method) && ("ownerAccountId=" + INTERNAL_OWNER.get()).equals(query)
                        && path.endsWith("/internal-test-mall/profile") && !CORE_MAPPER.readTree(body).has("notifyType")) {
                    respond(exchange, "{\"code\":\"0000\"}");
                } else if ("PUT".equals(method) && ("ownerAccountId=" + INTERNAL_OWNER.get()).equals(query)
                        && path.endsWith("/internal-test-mall/notification")
                        && CORE_MAPPER.readTree(body).equals(CORE_MAPPER.readTree("{\"notifyType\":\"MQ\"}"))) {
                    respond(exchange, "{\"code\":\"0000\"}");
                } else {
                    respond(exchange, "{\"code\":\"0004\"}");
                }
                return;
            }
            MANAGED_CORE_REQUESTS.add(method + " " + path + " " + body);
            String data = switch (method) {
                case "GET" -> """
                        [{"mallId":"managed-mall","name":"已登记商城","enabled":true,"callbackUrl":"https://example.test"}]
                        """;
                case "POST" -> """
                        {"mallId":"managed-mall","token":"%s"}
                        """.formatted(path.endsWith("rotate-credential") ? "replacement-test-token" : "first-test-token");
                default -> "null";
            };
            respond(exchange, "{\"code\":\"0000\",\"data\":" + data + "}");
        }
    }

    private static void registerCore(HttpExchange exchange) throws IOException {
        try (exchange) {
            String registrationId = exchange.getRequestURI().getPath().replace("/admin/group-buy/malls/onboarding/", "");
            if (!"PUT".equals(exchange.getRequestMethod()) || !registrationId.matches("[0-9a-f-]{36}")
                    || !("Bearer " + CORE_TOKEN).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }
            ObjectNode payload = (ObjectNode) CORE_MAPPER.readTree(exchange.getRequestBody());
            String callback = payload.path("callbackUrl").asText();
            if (callback.endsWith("/conflict")) {
                respond(exchange, "{\"code\":\"E0054\",\"data\":null}");
                return;
            }
            JsonNode prior = REGISTRATIONS.get(registrationId);
            if (payload.path("mallId").isNull()) {
                if (prior == null) {
                    payload.put("mallId", Long.toString(CORE_MALL_IDS.getAndIncrement()));
                } else {
                    payload.set("mallId", prior.path("mallId"));
                }
            }
            if (prior == null) {
                prior = REGISTRATIONS.putIfAbsent(registrationId, payload);
            }
            if (prior == null && callback.endsWith("/timeout")) {
                exchange.sendResponseHeaders(502, -1);
            } else if (prior != null && !prior.equals(payload)) {
                exchange.sendResponseHeaders(409, -1);
            } else {
                String token = prior == null ? "\"first-credential-for-test-only\"" : "null";
                respond(exchange, "{\"code\":\"0000\",\"data\":{\"mallId\":\"" + payload.path("mallId").asText()
                        + "\",\"token\":" + token + "}}");
            }
        }
    }

    private static void respond(HttpExchange exchange, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private String withVersion(String payload, JsonNode application) throws Exception {
        return withVersion(payload, application.path("version").asLong());
    }

    private String withVersion(String payload, long version) throws Exception {
        return ((ObjectNode) mapper.readTree(payload)).put("version", version).toString();
    }

    private ResultActions changeApplicant(String applicant, long id, String action, String payload) throws Exception {
        String path = MERCHANT + "/{id}/{action}";
        return mvc.perform(merchant(post(path, id, action), applicant).contentType(APPLICATION_JSON).content(payload));
    }

    private ResultActions submit(String actor, String key, String payload) throws Exception {
        return mvc.perform(merchant(post(MERCHANT), actor).header("Idempotency-Key", key)
                        .contentType(APPLICATION_JSON).content(payload)).andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder merchant(MockHttpServletRequestBuilder request, String actor) {
        return request.header("Authorization", "Bearer merchant-service-onboarding-test-only")
                .header("X-Merchant-Actor-Id", actor);
    }

    private ResultActions operation(String admin, long id, String action, String payload) throws Exception {
        return mvc.perform(post(OPS + "/{id}/{action}", id, action).header("Authorization", admin)
                .contentType(APPLICATION_JSON).content(payload));
    }

    private String admin() throws Exception {
        return "Bearer " + data(mvc.perform(post("/ops/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"username\":\"onboarding-test-admin\",\"password\":\"onboarding-admin-test-pass\"}"))
                .andExpect(status().isOk())).path("token").asText();
    }

    private JsonNode data(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }
}
