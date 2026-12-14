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
import org.springframework.mock.web.MockHttpServletResponse;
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
                + "classpath:db/migration/2026-12-09-1-platform-login-identity.sql",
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
    private static final Map<String, JsonNode> REGISTRATIONS = new ConcurrentHashMap<>();
    private static final List<String> MANAGED_CORE_REQUESTS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final HttpServer CORE = startCore();

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void coreProperties(DynamicPropertyRegistry registry) {
        registry.add("groupbuy.ops.core.base-url", () -> "http://127.0.0.1:" + CORE.getAddress().getPort());
        registry.add("groupbuy.ops.core.admin-token", () -> CORE_TOKEN);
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
        changeApplicant("applicant-1", id, "callback", withVersion("{\"callbackUrl\":\"https://mall.example.test/new\"}", first))
                .andExpect(status().isConflict());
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
        changeApplicant(actor, historicalId, "callback", withVersion("{\"callbackUrl\":\"https://mall.example.test/new\"}", 0))
                .andExpect(status().isNotFound());
        var fresh = data(submit(actor, "fresh-submission-for-same-number", APPLICATION));
        assertThat(fresh.path("id").asLong()).isNotEqualTo(historicalId);
        mvc.perform(merchant(get(MERCHANT), actor)).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(fresh.path("id").asLong()));
        assertThat(detail(admin(), historicalId).path("mallId").asText()).isEqualTo("legacy-mall");
    }

    @Test
    void reviewVersionAndCallbackVersionProtectTheOpeningDecision() throws Exception {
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
        assertThat(approved.path("mallId").asText()).matches("[a-z0-9][a-z0-9_-]{0,31}");
        assertThat(approved.path("commissionPassed").isNull()).isTrue();
        assertThat(detail(admin, id).path("commissionPassed").isNull()).isTrue();
        var failed = data(operation(admin, id, "commission", "{\"version\":"
                + approved.path("version").asLong() + ",\"passed\":false,\"note\":\"测试未通过\"}")
                .andExpect(status().isOk()));
        assertThat(failed.path("commissionPassed").isBoolean()).isTrue();
        assertThat(failed.path("commissionPassed").asBoolean()).isFalse();
        var commissioned = data(operation(admin, id, "commission", "{\"version\":"
                + failed.path("version").asLong() + ",\"passed\":true,\"note\":\"测试通过\"}")
                .andExpect(status().isOk()));
        assertThat(commissioned.path("commissionPassed").asBoolean()).isTrue();
        String newAddress = "{\"callbackUrl\":\"https://mall.example.test/new\"}";
        changeApplicant("applicant-3", id, "callback", newAddress).andExpect(status().isBadRequest());
        changeApplicant("applicant-3", id, "callback", withVersion(newAddress, commissioned)).andExpect(status().isOk());
        changeApplicant("applicant-3", id, "callback", withVersion(newAddress.replace("/new", "/old"), commissioned))
                .andExpect(status().isConflict());
        var changed = data(mvc.perform(get(OPS + "/{id}", id).header("Authorization", admin))
                .andExpect(status().isOk()));
        assertThat(changed.path("commissionPassed").isNull()).isTrue();
        assertThat(changed.path("callbackUrl").asText()).isEqualTo("https://mall.example.test/new");
        operation(admin, id, "open", "{\"version\":" + changed.path("version").asLong() + "}")
                .andExpect(status().isConflict());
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
    void concurrentReviewChangesOneVersionAndOpeningReturnsOneCredential() throws Exception {
        long id = data(submit("applicant-race", "review-open-race", APPLICATION)).path("id").asLong();
        String admin = admin();
        String reviewVersion = version(detail(admin, id));
        var workers = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> review = () -> operation(admin, id, "approve", reviewVersion)
                    .andReturn().getResponse().getStatus();
            var approvals = workers.invokeAll(List.of(review, review));
            assertThat(List.of(approvals.get(0).get(), approvals.get(1).get())).containsExactlyInAnyOrder(200, 409);
            JsonNode approved = detail(admin, id);
            JsonNode commissioned = data(operation(admin, id, "commission", "{\"version\":"
                    + approved.path("version").asLong() + ",\"passed\":true,\"note\":\"联调通过\"}").andExpect(status().isOk()));
            String openingVersion = version(commissioned);
            Callable<MockHttpServletResponse> open = () -> operation(admin, id, "open", openingVersion).andReturn().getResponse();
            var openings = workers.invokeAll(List.of(open, open));
            var returnedCredentials = new ArrayList<String>();
            for (var reply : openings) {
                MockHttpServletResponse result = reply.get();
                assertThat(result.getStatus()).isIn(200, 409);
                JsonNode token = mapper.readTree(result.getContentAsByteArray()).at("/data/token");
                if (token.isTextual()) {
                    returnedCredentials.add(token.asText());
                }
            }
            assertThat(returnedCredentials).containsExactly("first-credential-for-test-only");
            assertThat(detail(admin, id).path("status").asText()).isEqualTo("OPENED");
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void coreSuccessFollowedByLostResponseFreezesTheAddressAndReplaysTheSameRegistration() throws Exception {
        String applicant = "applicant-replay";
        long id = data(submit(applicant, "uncertain-open", APPLICATION.replace("/onboarding", "/timeout"))).path("id").asLong();
        String admin = admin();
        JsonNode commissioned = commission(admin, id);
        operation(admin, id, "open", version(commissioned)).andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("E1007"));
        JsonNode pending = detail(admin, id);
        assertThat(pending.path("openingPending").asBoolean()).isTrue();
        operation(admin, id, "open", version(commissioned)).andExpect(status().isConflict());
        changeApplicant(applicant, id, "callback",
                withVersion("{\"callbackUrl\":\"https://mall.example.test/other\"}", pending))
                .andExpect(status().isConflict());
        operation(admin, id, "open", version(pending)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.mallId").value(commissioned.path("mallId").asText()))
                .andExpect(jsonPath("$.data.token").isEmpty());
        mvc.perform(merchant(get(MERCHANT + "/{id}", id), applicant)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPENED"))
                .andExpect(jsonPath("$.data.openingPending").value(false));
        assertThat(REGISTRATIONS.values().stream()
                .filter(payload -> payload.path("mallId").asText().equals(commissioned.path("mallId").asText())))
                .hasSize(1);
    }

    @Test
    void operatorCanReviewButOnlySuperAdminCanOpenAndReceiveFirstCredential() throws Exception {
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
        JsonNode commissioned = commission(operator, id);
        operation(operator, id, "open", version(commissioned)).andExpect(status().isForbidden());
        operation(admin, id, "open", version(commissioned)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.token").value("first-credential-for-test-only"));
        operation(admin, id, "open", version(commissioned)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isEmpty());
    }

    @Test
    void occupiedMallNumberKeepsTheOriginalApplicationAvailableForReconciliation() throws Exception {
        long id = data(submit("applicant-conflict", "conflict", APPLICATION.replace("/onboarding", "/conflict"))).path("id").asLong();
        String admin = admin();
        JsonNode commissioned = commission(admin, id);
        operation(admin, id, "open", version(commissioned)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E1008"));
        JsonNode pending = detail(admin, id);
        assertThat(pending.path("status").asText()).isEqualTo("PENDING_OPEN");
        assertThat(pending.path("mallId").asText()).isEqualTo(commissioned.path("mallId").asText());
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
        JsonNode commissioned = commission(admin, id);
        jdbc.execute("ALTER TABLE ops_audit_log ADD CONSTRAINT reject_test_open CHECK "
                + "(action <> 'OPEN_MALL_APPLICATION' OR target <> '" + id + "' OR outcome <> 'SUCCESS')");
        try {
            operation(admin, id, "open", version(commissioned)).andExpect(status().isGatewayTimeout());
        } finally {
            jdbc.execute("ALTER TABLE ops_audit_log DROP CONSTRAINT reject_test_open");
        }
        JsonNode pending = detail(admin, id);
        assertThat(pending.path("openingPending").asBoolean()).isTrue();
        assertThat(pending.path("status").asText()).isEqualTo("PENDING_OPEN");
        operation(admin, id, "open", version(pending)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isEmpty());
        assertThat(detail(admin, id).path("status").asText()).isEqualTo("OPENED");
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

    private JsonNode commission(String session, long id) throws Exception {
        JsonNode approved = data(operation(session, id, "approve", version(detail(session, id))).andExpect(status().isOk()));
        return data(operation(session, id, "commission", "{\"version\":"
                + approved.path("version").asLong() + ",\"passed\":true,\"note\":\"联调通过\"}").andExpect(status().isOk()));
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
            server.start();
            return server;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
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
            JsonNode payload = CORE_MAPPER.readTree(exchange.getRequestBody());
            String callback = payload.path("callbackUrl").asText();
            if (callback.endsWith("/conflict")) {
                respond(exchange, "{\"code\":\"E0054\",\"data\":null}");
                return;
            }
            JsonNode prior = REGISTRATIONS.putIfAbsent(registrationId, payload);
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
        var request = "callback".equals(action) ? put(path, id, action) : post(path, id, action);
        return mvc.perform(merchant(request, applicant).contentType(APPLICATION_JSON).content(payload));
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
