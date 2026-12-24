package groupbuy.ops;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.trigger.job.OpsLogoutRetryJob;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.redisson.api.RedissonClient;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 从已有运营前端的 HTTP 契约验证系统管理及会话行为。 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ops-system;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/migration/2026-12-04-1-ops-system.sql,"
                + "classpath:db/migration/2026-12-04-2-ops-parameter-config.sql,"
                + "classpath:db/migration/2026-12-07-3-ops-platform-permissions.sql,"
                + "classpath:db/migration/2026-12-09-1-platform-login-identity.sql,"
                + "classpath:db/migration/2026-12-09-3-ops-logout-task.sql,"
                + "classpath:db/migration/2026-12-24-1-ops-internal-platform-access.sql,"
                + "classpath:db/migration/2026-12-24-2-ops-internal-developer.sql",
        "groupbuy.ops.logout.encryption-key=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "groupbuy.ops.logout.retry-scan-interval=PT1H",
        "groupbuy.ops.bootstrap.username=system-test-admin",
        "groupbuy.ops.bootstrap.password=admin-test-only-pass"
})
@Import(SystemHttpIntegrationTest.InMemorySessions.class)
class SystemHttpIntegrationTest {

    private static final String BASE = "/ops/api/v1";
    private static final String STAFF_PASSWORD = "staff-test-only-pass";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ApplicationContext context;

    @Test
    void unifiedPasswordLoginIssuesAnOperatorSessionWithMerchantCapabilityDisabled() throws Exception {
        assertThat(context.getBeansOfType(JavaMailSender.class)).isEmpty();
        assertThat(context.getBeansOfType(RedissonClient.class)).isEmpty();
        mvc.perform(post("/merchant/api/v1/auth/registration-code").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"applicant@example.test\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/merchant/api/v1/onboarding/applications"))
                .andExpect(status().isNotFound());
        var result = mvc.perform(post("/platform/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"username\":\"system-test-admin\",\"password\":\"admin-test-only-pass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountType").value("OPERATOR"))
                .andExpect(jsonPath("$.data.username").value("system-test-admin"))
                .andReturn();
        String token = body(result.getResponse().getContentAsByteArray()).path("data").path("token").asText();
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("SUPER_ADMIN"));
    }

    @Test
    void systemLoginReturnsFrontendContractAndOnlyAvailablePermissions() throws Exception {
        String session = admin();
        JsonNode user = body(mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.username").value("system-test-admin"))
                .andExpect(jsonPath("$.data.roles[0]").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.data.menus").isArray())
                .andReturn().getResponse().getContentAsByteArray()).path("data");
        assertThat(user.path("permissionCodes")).isNotEmpty();
        assertThat(StreamSupport.stream(user.path("permissionCodes").spliterator(), false).map(JsonNode::asText).toList())
                .contains("system:user:list", "onboarding:application:list", "onboarding:application:review",
                        "config:mall", "config:mall:list", "config:mall:update", "config:mall:enable", "config:mall:rotate-credential")
                .doesNotContain("workbench:dashboard", "campaign:list", "onboarding:application:commission");
        mvc.perform(get(BASE + "/system/roles").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(3));
        mvc.perform(get(BASE + "/system/permissions").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray());
        mvc.perform(post(BASE + "/auth/logout").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isOk());
        unauthorized(session);
    }

    @Test
    void operatorSessionIsBoundToItsPlatformAndInternalCannotOperateExternalIntake() throws Exception {
        String external = admin();
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, external)
                        .header("X-Ops-Platform", "INTERNAL"))
                .andExpect(status().isForbidden());

        String internal = "Bearer " + body(mvc.perform(post(BASE + "/auth/login")
                        .header("X-Ops-Platform", "INTERNAL").contentType(APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "username", "system-test-admin", "password", "admin-test-only-pass"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray())
                .at("/data/token").asText();
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, internal))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, internal)
                        .header("X-Ops-Platform", "INTERNAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissionCodes[?(@ == 'onboarding:application:list')]").isEmpty());
        mvc.perform(get(BASE + "/onboarding/applications").header(HttpHeaders.AUTHORIZATION, internal)
                        .header("X-Ops-Platform", "INTERNAL"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ordinaryOperatorCannotSignInToInternalPlatformWithoutPermission() throws Exception {
        create(admin(), "external-only-operator", "OPERATOR");
        mvc.perform(post(BASE + "/auth/login").header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(Map.of(
                                "username", "external-only-operator", "password", STAFF_PASSWORD))))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorCreatesInternalDeveloperWithAnInternalOnlySession() throws Exception {
        String admin = admin();
        String internalAdmin = "Bearer " + body(mvc.perform(post(BASE + "/auth/login")
                        .header("X-Ops-Platform", "INTERNAL").contentType(APPLICATION_JSON).content("""
                                {"username":"system-test-admin","password":"admin-test-only-pass"}
                                """)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray())
                .at("/data/token").asText();
        String account = """
                {"username":"internal-owner","displayName":"内接负责人",
                 "password":"staff-test-only-pass","roles":["INTERNAL_DEVELOPER"]}
                """;
        mvc.perform(post(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content(account))
                .andExpect(status().isForbidden());
        long owner = body(mvc.perform(post(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, internalAdmin)
                        .header("X-Ops-Platform", "INTERNAL").contentType(APPLICATION_JSON).content(account))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).at("/data/id").asLong();
        mvc.perform(get(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.username == 'internal-owner')]").isEmpty());
        mvc.perform(put(BASE + "/system/users/{id}/enabled", owner).header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isNotFound());
        String credentials = """
                {"username":"internal-owner","password":"staff-test-only-pass"}
                """;
        mvc.perform(post(BASE + "/auth/login").contentType(APPLICATION_JSON).content(credentials))
                .andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/auth/login").header("X-Ops-Platform", "INTERNAL")
                        .contentType(APPLICATION_JSON).content(credentials))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.roles[0]").value("INTERNAL_DEVELOPER"))
                .andExpect(jsonPath("$.data.user.permissionCodes[?(@ == 'config:mall:list')]").isNotEmpty())
                .andExpect(jsonPath("$.data.user.permissionCodes[?(@ == 'config:mall:register')]").isEmpty());
        mvc.perform(post(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, internalAdmin)
                        .header("X-Ops-Platform", "INTERNAL").contentType(APPLICATION_JSON).content("""
                                {"username":"invalid-mixed-user","displayName":"混用角色",
                                 "password":"staff-test-only-pass","roles":["INTERNAL_DEVELOPER","DEVELOPER"]}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void roleChangeAppliesOnNextRequestWithoutReplacingSession() throws Exception {
        String admin = admin();
        long id = create(admin, "role-test-user", "OPERATOR");
        String session = login("role-test-user", STAFF_PASSWORD);
        mvc.perform(get(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isForbidden());
        change(admin, id, "roles", "{\"roles\":[\"SUPER_ADMIN\"]}");
        mvc.perform(get(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isOk());
        change(admin, id, "roles", "{\"roles\":[\"OPERATOR\"]}");
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("OPERATOR"));
        mvc.perform(get(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isForbidden());
    }

    @Test
    void disableAndResetInvalidateUnusedOldSessions() throws Exception {
        String admin = admin();
        long id = create(admin, "session-test-user", "OPERATOR");
        String first = login("session-test-user", STAFF_PASSWORD);
        String second = login("session-test-user", STAFF_PASSWORD);
        assertThat(first).isNotEqualTo(second);
        change(admin, id, "enabled", "{\"enabled\":false}");
        unauthorized(first);
        change(admin, id, "enabled", "{\"enabled\":true}");
        unauthorized(second);
        first = login("session-test-user", STAFF_PASSWORD);
        second = login("session-test-user", STAFF_PASSWORD);
        change(admin, id, "password", "{\"password\":\"staff-reset-test-pass\"}");
        unauthorized(first);
        unauthorized(second);
        String fresh = login("session-test-user", "staff-reset-test-pass");
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, fresh))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("session-test-user"));
    }

    @Test
    void protectedRequestRejectsStaleSessionBeforeValidatingItsBody() throws Exception {
        String admin = admin();
        long id = create(admin, "validation-order-user", "OPERATOR");
        String disabled = login("validation-order-user", STAFF_PASSWORD);
        change(admin, id, "enabled", "{\"enabled\":false}");
        mvc.perform(put(BASE + "/system/users/{id}/enabled", id).header(HttpHeaders.AUTHORIZATION, disabled)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E1002"));
        change(admin, id, "enabled", "{\"enabled\":true}");
        String reset = login("validation-order-user", STAFF_PASSWORD);
        change(admin, id, "password", "{\"password\":\"reset-validation-pass\"}");
        mvc.perform(put(BASE + "/system/users/{id}/roles", id).header(HttpHeaders.AUTHORIZATION, reset)
                        .contentType(APPLICATION_JSON).content("{invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E1002"));
        mvc.perform(put(BASE + "/system/users/{id}/enabled", id).header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E1001"));
    }

    @Test
    void emailBindingChecksSessionBeforeParsingOrValidatingItsBody() throws Exception {
        String admin = admin();
        long id = create(admin, "binding-validation-user", "OPERATOR");
        String disabled = login("binding-validation-user", STAFF_PASSWORD);
        change(admin, id, "enabled", "{\"enabled\":false}");

        mvc.perform(post(BASE + "/auth/email/code").header(HttpHeaders.AUTHORIZATION, disabled)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E2002"));
        mvc.perform(post(BASE + "/auth/email/bind").header(HttpHeaders.AUTHORIZATION, disabled)
                        .contentType(APPLICATION_JSON).content("{"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E2002"));
        mvc.perform(post(BASE + "/auth/email/bind").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"));
    }

    @Test
    void systemAdministratorCanReadHistoricalAuditEntriesThroughMapper() throws Exception {
        String session = admin();
        mvc.perform(get(BASE + "/system/audit-logs").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].action").value("BOOTSTRAP_ADMIN"))
                .andExpect(jsonPath("$.data[0].createdAt").isString());
    }

    @Test
    void failedAuditRollsBackPasswordAndSessionVersionTogether() throws Exception {
        String admin = admin();
        long id = create(admin, "transaction-test-user", "OPERATOR");
        String staff = login("transaction-test-user", STAFF_PASSWORD);
        // 只在本测试的 H2 库注入审计写入失败，验证仓储事务覆盖整条写入。
        jdbc.execute("ALTER TABLE ops_audit_log ADD CONSTRAINT reject_test_reset CHECK (action <> 'RESET_PASSWORD')");
        try {
            mvc.perform(put(BASE + "/system/users/{id}/password", id).header(HttpHeaders.AUTHORIZATION, admin)
                            .contentType(APPLICATION_JSON).content("{\"password\":\"rejected-test-pass\"}"))
                    .andExpect(status().isInternalServerError());
        } finally {
            jdbc.execute("ALTER TABLE ops_audit_log DROP CONSTRAINT reject_test_reset");
        }
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, staff))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("transaction-test-user"));
        login("transaction-test-user", STAFF_PASSWORD);
    }

    @Test
    void logoutSucceedsWhenAuditTemporarilyFailsAfterRevocation() throws Exception {
        String admin = admin();
        long userId = create(admin, "logout-audit-test-user", "OPERATOR");
        String session = login("logout-audit-test-user", STAFF_PASSWORD);
        jdbc.execute("ALTER TABLE ops_audit_log ADD CONSTRAINT reject_test_logout CHECK (action <> 'LOGOUT' OR actor_id <> "
                + userId + ")");
        try {
            mvc.perform(post(BASE + "/auth/logout").header(HttpHeaders.AUTHORIZATION, session))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
            unauthorized(session);
        } finally {
            jdbc.execute("ALTER TABLE ops_audit_log DROP CONSTRAINT reject_test_logout");
        }

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ops_logout_task WHERE actor_id = ? AND completed_at IS NULL", Integer.class, userId))
                .isEqualTo(1);
        jdbc.update("UPDATE ops_logout_task SET next_attempt_at = CURRENT_TIMESTAMP(3) WHERE actor_id = ?", userId);
        OpsLogoutRetryJob retryJob = context.getBean(OpsLogoutRetryJob.class);
        retryJob.retry();
        retryJob.retry();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_audit_log WHERE actor_id = ? AND action = 'LOGOUT'",
                Integer.class, userId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ops_logout_task WHERE actor_id = ? AND completed_at IS NOT NULL AND token_ciphertext IS NULL",
                Integer.class, userId)).isEqualTo(1);
    }

    @Test
    void logoutPreservesSessionIfDurableTaskCannotBeWritten() throws Exception {
        String admin = admin();
        long userId = create(admin, "logout-storage-test-user", "OPERATOR");
        String session = login("logout-storage-test-user", STAFF_PASSWORD);
        jdbc.execute("ALTER TABLE ops_logout_task ADD CONSTRAINT reject_test_logout_task CHECK (actor_id <> "
                + userId + ")");
        try {
            mvc.perform(post(BASE + "/auth/logout").header(HttpHeaders.AUTHORIZATION, session))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("E1000"));
            mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, session))
                    .andExpect(status().isOk());
        } finally {
            jdbc.execute("ALTER TABLE ops_logout_task DROP CONSTRAINT reject_test_logout_task");
        }
    }

    @Test
    void merchantUsernameConflictRollsBackOperatorAccountRolesAndAudit() throws Exception {
        String admin = admin();
        String username = "00424242";
        jdbc.update("INSERT INTO platform_login_identity (account_type, account_id, username) VALUES ('MERCHANT', ?, ?)",
                424242L, username);
        Integer roleCount = jdbc.queryForObject("SELECT COUNT(*) FROM ops_user_role", Integer.class);
        Integer createAuditCount = jdbc.queryForObject("SELECT COUNT(*) FROM ops_audit_log WHERE action = 'CREATE_USER'",
                Integer.class);

        mvc.perform(post(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(Map.of(
                                "username", username, "displayName", "重名账号", "password", STAFF_PASSWORD,
                                "roles", new String[]{"OPERATOR"}))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E1005"));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_user WHERE username = ?", Integer.class, username))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_user_role", Integer.class)).isEqualTo(roleCount);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_audit_log WHERE action = 'CREATE_USER'", Integer.class))
                .isEqualTo(createAuditCount);
        assertThat(jdbc.queryForObject("SELECT account_type FROM platform_login_identity WHERE username = ?",
                String.class, username)).isEqualTo("MERCHANT");
    }

    private String admin() throws Exception {
        return login("system-test-admin", "admin-test-only-pass");
    }

    private String login(String username, String password) throws Exception {
        byte[] response = mvc.perform(post(BASE + "/auth/login").contentType(APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn().getResponse().getContentAsByteArray();
        return "Bearer " + body(response).at("/data/token").asText();
    }

    private long create(String admin, String username, String role) throws Exception {
        byte[] response = mvc.perform(post(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(Map.of(
                                "username", username, "displayName", username, "password", STAFF_PASSWORD,
                                "roles", new String[]{role}))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        return body(response).at("/data/id").asLong();
    }

    private void change(String admin, long userId, String field, String payload) throws Exception {
        mvc.perform(put(BASE + "/system/users/{id}/{field}", userId, field)
                        .header(HttpHeaders.AUTHORIZATION, admin).contentType(APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());
    }

    private void unauthorized(String session) throws Exception {
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E1002"));
    }

    private JsonNode body(byte[] response) throws Exception {
        return mapper.readTree(response);
    }
    @TestConfiguration
    static class InMemorySessions {
        @Bean
        @Primary
        SaTokenDao testSessionStore() {
            return new SaTokenDaoDefaultImpl();
        }
    }

}
