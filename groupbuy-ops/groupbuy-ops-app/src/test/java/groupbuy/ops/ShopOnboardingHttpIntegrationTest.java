package groupbuy.ops;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopMallStatusPort;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 从 HTTP 入口验证商城申请归属、运营审核和开户事务。 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ops-shop-onboarding;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/migration/2026-12-04-1-ops-system.sql,"
                + "classpath:db/migration/2026-12-04-2-ops-parameter-config.sql,"
                + "classpath:db/migration/2026-12-07-3-ops-platform-permissions.sql,"
                + "classpath:db/migration/legacy-merchant/2026-12-08-1-merchant-account.sql,"
                + "classpath:db/migration/2026-12-09-1-platform-login-identity.sql,"
                + "classpath:db/migration/2026-12-10-1-shop-onboarding.sql,"
                + "classpath:db/migration/2026-12-10-3-shop-onboarding-notification.sql",
        "groupbuy.ops.shop-intake-service-token=shop-intake-onboarding-test-only-token",
        "groupbuy.ops.bootstrap.username=shop-onboarding-test-admin",
        "groupbuy.ops.bootstrap.password=shop-onboarding-admin-test-pass"
})
@Import(SystemHttpIntegrationTest.InMemorySessions.class)
class ShopOnboardingHttpIntegrationTest {
    private static final String INTAKE = "/internal/mall/v1/shop-onboarding/applications";
    private static final String OPS = "/ops/api/v1/shop-onboarding/applications";
    private static final String APPLICATION = """
            {"externalShopId":"seller-001","shopName":"测试商铺","phone":"+86 13800138000","email":"Owner@example.com"}
            """;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private IShopMallStatusPort malls;

    @BeforeAll
    static void prepareContactSchema(@Autowired JdbcTemplate jdbc) {
        // H2 使用隐式计算列，并将 MySQL 合并 ALTER 拆为单条语句。
        jdbc.execute("ALTER TABLE merchant_account ALTER COLUMN password_hash DROP NOT NULL");
        jdbc.execute("ALTER TABLE platform_login_identity ADD COLUMN pending_email VARCHAR(254)");
        jdbc.execute("""
                ALTER TABLE platform_login_identity ADD COLUMN claimed_email VARCHAR(254)
                    GENERATED ALWAYS AS (COALESCE(verified_email, pending_email))
                """);
        jdbc.execute("CREATE UNIQUE INDEX uk_platform_login_claimed_email ON platform_login_identity (claimed_email)");
        jdbc.execute("""
                CREATE TABLE ops_shop_membership (
                    shop_account_id BIGINT NOT NULL REFERENCES ops_shop_account(id),
                    merchant_account_id BIGINT NOT NULL REFERENCES merchant_account(id),
                    status VARCHAR(32) NOT NULL,
                    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                    PRIMARY KEY (shop_account_id, merchant_account_id)
                )
                """);
    }

    @Test
    void sameKeyReplaysButChangedPayloadAndSecondKeyConflict() throws Exception {
        var first = data(submit("mall-one", "request-1", APPLICATION).andExpect(status().isOk()));
        long id = first.path("applicationId").asLong();
        assertThat(id).isPositive();
        assertThat(first.path("status").asText()).isEqualTo("PENDING_REVIEW");
        assertThat(first.path("email").asText()).isEqualTo("owner@example.com");
        assertThat(first.path("createdAt").asText()).isNotBlank();
        assertThat(data(submit("mall-one", "request-1", APPLICATION).andExpect(status().isOk()))
                .path("applicationId").asLong()).isEqualTo(id);
        submit("mall-one", "request-1", APPLICATION.replace("测试商铺", "其他商铺")).andExpect(status().isConflict());
        submit("mall-one", "request-2", APPLICATION).andExpect(status().isConflict());
        submit("mall-two", "request-1", APPLICATION).andExpect(status().isOk());
        mvc.perform(authenticate(get(INTAKE + "/{id}", id), "mall-two")).andExpect(status().isNotFound());
        mvc.perform(authenticate(post(INTAKE + "/{id}/resubmit", id), "mall-two").contentType(APPLICATION_JSON)
                .content("{\"shopName\":\"其他商铺\",\"phone\":\"1234\",\"email\":\"other@example.com\",\"version\":0}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void intakeAuthenticatesBeforeBindingAndValidatesContactDetails() throws Exception {
        mvc.perform(post(INTAKE).header("X-Mall-Id", "mall-one").contentType(APPLICATION_JSON).content("{"))
                .andExpect(status().isUnauthorized());
        submit("mall-one", "bad-email", APPLICATION.replace("Owner@example.com", "invalid@"))
                .andExpect(status().isBadRequest());
        submit("mall-one", "bad-shop", APPLICATION.replace("seller-001", "seller/001"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void concurrentInitialSubmissionsReplayOneApplication() throws Exception {
        String mall = "mall-concurrent-submit";
        var ready = new CountDownLatch(2);
        Callable<Long> submitter = () -> {
            ready.countDown();
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            return data(submit(mall, "same-key", APPLICATION).andExpect(status().isOk()))
                    .path("applicationId").asLong();
        };
        var senders = Executors.newFixedThreadPool(2);
        try {
            var results = senders.invokeAll(List.of(submitter, submitter), 15, TimeUnit.SECONDS);
            assertThat(results.get(0).get()).isPositive().isEqualTo(results.get(1).get());
        } finally {
            senders.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_shop_application WHERE mall_id = ?", Integer.class, mall))
                .isEqualTo(1);
    }

    @Test
    void reviewerCanRejectAndApproveAResubmissionOfTheSameApplication() throws Exception {
        String mall = "mall-resubmit";
        String original = APPLICATION.replace("Owner@example.com", "before@example.com");
        long id = data(submit(mall, "request-1", original).andExpect(status().isOk())).path("applicationId").asLong();
        String admin = login("shop-onboarding-test-admin", "shop-onboarding-admin-test-pass");
        String developer = createAndLogin(admin, "shop-test-developer", "DEVELOPER");
        String operator = createAndLogin(admin, "shop-test-operator", "OPERATOR");
        mvc.perform(get("/ops/api/v1/auth/me").header("Authorization", operator))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.permissionCodes", hasItems(
                        "onboarding:shop-application", "onboarding:shop-application:list", "onboarding:shop-application:review")));
        mvc.perform(get(OPS)).andExpect(status().isUnauthorized());
        mvc.perform(get(OPS).header("Authorization", developer)).andExpect(status().isForbidden());
        decision(developer, id, "approve", Map.of("version", 0)).andExpect(status().isForbidden());
        mvc.perform(get(OPS).header("Authorization", operator).param("status", "PENDING_REVIEW")
                        .param("afterId", Long.toString(id - 1)).param("limit", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].applicationId").value(id));

        decision(operator, id, "reject", Map.of("version", 0, "reason", "   ")).andExpect(status().isBadRequest());
        decision(operator, id, "reject", Map.of("version", 0, "reason", "请更新联系人"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("REJECTED"));
        mvc.perform(authenticate(get(INTAKE + "/{id}", id), mall)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rejectionReason").value("请更新联系人"));

        resubmit(mall, id, 0).andExpect(status().isConflict());
        resubmit(mall, id, 1)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.applicationId").value(id))
                .andExpect(jsonPath("$.data.email").value("after@example.com"))
                .andExpect(jsonPath("$.data.status").value("PENDING_REVIEW"));
        submit(mall, "request-1", original).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2));
        decision(operator, id, "approve", Map.of("version", 0)).andExpect(status().isConflict());
        decision(operator, id, "approve", Map.of("version", 2)).andExpect(status().isConflict());
        when(malls.isEnabled(mall)).thenAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return true;
        });
        long shopAccountId = data(decision(operator, id, "approve", Map.of("version", 2)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPENED"))).path("shopAccountId").asLong();
        assertThat(shopAccountId).isPositive();
        assertThat(jdbc.queryForObject("SELECT shop_name FROM ops_shop_account WHERE id = ?", String.class, shopAccountId))
                .isEqualTo("补交后商铺");
        assertThat(jdbc.queryForList("SELECT decision FROM ops_shop_application_review WHERE application_id = ? "
                + "ORDER BY application_version", String.class, id)).containsExactly("REJECTED", "APPROVED");
        assertThat(jdbc.queryForList("SELECT channel FROM ops_shop_notification WHERE application_id = ? "
                + "ORDER BY application_version, channel", String.class, id)).containsExactly("CALLBACK", "CALLBACK", "EMAIL");
        assertThat(jdbc.queryForObject("SELECT m.email FROM merchant_account m JOIN ops_shop_membership s "
                + "ON m.id = s.merchant_account_id WHERE s.shop_account_id = ?", String.class, shopAccountId))
                .isEqualTo("after@example.com");
    }

    @Test
    void concurrentApprovalsOnlyOpenOneShop() throws Exception {
        String mall = "mall-concurrent-approval";
        long id = data(submit(mall, "request-1", APPLICATION.replace("Owner@example.com", "concurrent@example.com"))
                .andExpect(status().isOk())).path("applicationId").asLong();
        String admin = login("shop-onboarding-test-admin", "shop-onboarding-admin-test-pass");
        var bothReady = new CountDownLatch(2);
        when(malls.isEnabled(mall)).thenAnswer(invocation -> {
            bothReady.countDown();
            assertThat(bothReady.await(10, TimeUnit.SECONDS)).isTrue();
            return true;
        });
        var reviewers = Executors.newFixedThreadPool(2);
        try {
            var first = reviewers.submit(() -> decision(admin, id, "approve", Map.of("version", 0))
                    .andReturn().getResponse().getStatus());
            var second = reviewers.submit(() -> decision(admin, id, "approve", Map.of("version", 0))
                    .andReturn().getResponse().getStatus());
            assertThat(new int[]{first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(200, 409);
        } finally {
            reviewers.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_shop_account WHERE mall_id = ?", Integer.class, mall))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_shop_application_review WHERE application_id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_shop_notification WHERE application_id = ?", Integer.class, id))
                .isEqualTo(2);
    }

    @Test
    void failureOnTheSecondNotificationRollsBackAccountEnrollmentAndReview() throws Exception {
        String mall = "mall-opening-rollback";
        String email = "rollback@example.com";
        long id = data(submit(mall, "request-1", APPLICATION.replace("Owner@example.com", email))
                .andExpect(status().isOk())).path("applicationId").asLong();
        String admin = login("shop-onboarding-test-admin", "shop-onboarding-admin-test-pass");
        when(malls.isEnabled(mall)).thenReturn(true);
        // 邮件任务是事务中的最后一次写入，使用测试约束让它失败。
        jdbc.execute("ALTER TABLE ops_shop_notification ADD CONSTRAINT ck_test_opening_rollback "
                + "CHECK (mall_id <> 'mall-opening-rollback' OR channel <> 'EMAIL')");
        try {
            decision(admin, id, "approve", Map.of("version", 0)).andExpect(status().isInternalServerError());
        } finally {
            jdbc.execute("ALTER TABLE ops_shop_notification DROP CONSTRAINT ck_test_opening_rollback");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_shop_account WHERE mall_id = ?", Integer.class, mall)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM merchant_account WHERE email = ?", Integer.class, email)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_shop_application_review WHERE application_id = ?", Integer.class, id))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_shop_notification WHERE application_id = ?", Integer.class, id)).isZero();
        mvc.perform(authenticate(get(INTAKE + "/{id}", id), mall)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.data.version").value(0));
        decision(admin, id, "approve", Map.of("version", 0)).andExpect(status().isOk());
    }

    private ResultActions submit(String mallId, String key, String payload) throws Exception {
        return mvc.perform(authenticate(post(INTAKE), mallId).header("Idempotency-Key", key)
                .contentType(APPLICATION_JSON).content(payload));
    }

    private MockHttpServletRequestBuilder authenticate(MockHttpServletRequestBuilder request, String mallId) {
        return request.header("Authorization", "Bearer shop-intake-onboarding-test-only-token").header("X-Mall-Id", mallId);
    }

    private ResultActions resubmit(String mallId, long id, long version) throws Exception {
        return mvc.perform(authenticate(post(INTAKE + "/{id}/resubmit", id), mallId).contentType(APPLICATION_JSON)
                .content(mapper.writeValueAsBytes(Map.of("version", version, "shopName", "补交后商铺",
                        "phone", "13800138001", "email", "after@example.com"))));
    }

    private ResultActions decision(String user, long id, String action, Map<String, ?> payload) throws Exception {
        return mvc.perform(post(OPS + "/{id}/{action}", id, action).header("Authorization", user)
                .contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(payload)));
    }

    private String createAndLogin(String admin, String username, String role) throws Exception {
        String password = "shop-onboarding-staff-test-pass";
        mvc.perform(post("/ops/api/v1/system/users").header("Authorization", admin).contentType(APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("username", username, "displayName", username,
                                "password", password, "roles", new String[]{role}))))
                .andExpect(status().isOk());
        return login(username, password);
    }

    private String login(String username, String password) throws Exception {
        return "Bearer " + data(mvc.perform(post("/ops/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())).path("token").asText();
    }

    private JsonNode data(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }
}
