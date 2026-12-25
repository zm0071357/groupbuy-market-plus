package groupbuy.ops;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.cases.account.merchant.IMerchantRegistrationCaseService;
import groupbuy.ops.domain.mall.onboarding.adapter.port.ICoreMallRegistrationPort;
import groupbuy.ops.domain.mall.onboarding.adapter.port.ICoreMallRegistrationPort.MallRegistrationCredentialVO;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationActorVO;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.account.merchant.service.MerchantUsernameGenerator;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.infrastructure.adapter.repository.MallApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证开放平台承接的商家入驻接口及旧数据兼容。 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:merchant-onboarding;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/migration/2026-12-04-1-ops-system.sql,"
                + "classpath:db/migration/2026-12-04-2-ops-parameter-config.sql,"
                + "classpath:db/migration/2026-12-07-1-mall-onboarding.sql,"
                + "classpath:db/migration/2026-12-07-3-ops-platform-permissions.sql,"
                + "classpath:db/migration/2026-12-08-1-mall-onboarding-restore.sql,"
                + "classpath:db/migration/legacy-merchant/2026-12-08-1-merchant-account.sql,"
                + "classpath:db/migration/legacy-merchant/2026-12-08-2-onboarding-submission.sql,"
                + "classpath:db/migration/2026-12-09-1-platform-login-identity.sql",
        "spring.sql.init.data-locations=classpath:db/migration/2026-12-19-1-developer-mall-application.sql,"
                + "classpath:db/migration/2026-12-19-2-developer-mall-membership.sql",
        "groupbuy.ops.merchant-service-token=merchant-legacy-integration-test-token",
        "groupbuy.ops.bootstrap.username=merchant-onboarding-admin",
        "groupbuy.ops.bootstrap.password=merchant-onboarding-test-password",
        "groupbuy.merchant.enabled=true",
        "groupbuy.merchant.registration.hmac-key=merchant-onboarding-integration-test-key",
        "groupbuy.merchant.registration.mail-from=registration@example.test"
})
@Import(SystemHttpIntegrationTest.InMemorySessions.class)
class MerchantOnboardingHttpIntegrationTest {
    private static final String APPLICATIONS = "/merchant/api/v1/onboarding/applications";
    private static final String LEGACY = "/internal/merchant/v1/onboarding/applications";
    private static final String OPS = "/ops/api/v1/onboarding/applications";
    private static final String LEGACY_TOKEN = "Bearer merchant-legacy-integration-test-token";
    private static final String DEVELOPER = "onboarding-developer-session";
    private static final String OTHER_DEVELOPER = "onboarding-developer-other-session";
    private static final String STORE = "onboarding-store-session";
    private static final String APPLICATION = """
            {"name":"团一团测试商城","legalEntity":"测试公司","website":"https://mall.example.test",
             "contactName":"联系人","contactInfo":"team@example.test"}
            """;
    private static final String LEGACY_APPLICATION = """
            {"name":"团一团测试商城","callbackUrl":"https://mall.example.test/onboarding",
             "contactName":"联系人","contactInfo":"team@example.test"}
            """;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private IMerchantRegistrationCaseService registration;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoBean private IMerchantAuthCaseService auth;
    @MockitoBean private ICoreMallRegistrationPort core;
    @MockitoSpyBean private MallApplicationRepository applications;
    @MockitoSpyBean private MerchantUsernameGenerator usernames;

    @BeforeEach
    void existingSessions() {
        doThrow(new MerchantException(MerchantErrorCodeEnum.UNAUTHENTICATED)).when(auth).current(nullable(String.class));
        doReturn(new MerchantIdentityVO(41L, "developer@example.test", AccountRoleEnum.MALL_DEVELOPER))
                .when(auth).current(DEVELOPER);
        doReturn(new MerchantIdentityVO(42L, "someone-else@example.test", AccountRoleEnum.MALL_DEVELOPER))
                .when(auth).current(OTHER_DEVELOPER);
        doReturn(new MerchantIdentityVO(43L, "shop@example.test", AccountRoleEnum.MERCHANT))
                .when(auth).current(STORE);
    }

    @Test
    void developerCanSubmitMallDetailsWithoutAWebhook() throws Exception {
        mvc.perform(merchant(post(APPLICATIONS), DEVELOPER).header("X-Submission-Id", UUID.randomUUID().toString())
                        .contentType(APPLICATION_JSON).content("""
                                {"name":"团一团测试商城","legalEntity":"测试公司","website":"https://mall.example.test",
                                 "contactName":"联系人","contactInfo":"team@example.test"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.legalEntity").value("测试公司"))
                .andExpect(jsonPath("$.data.website").value("https://mall.example.test"))
                .andExpect(jsonPath("$.data.callbackUrl").doesNotExist())
                .andExpect(jsonPath("$.data.status").value("PENDING_REVIEW"));
    }

    @Test
    void registrationRepositoryRetriesUsernameAndCommitsBeforeReturning() {
        jdbc.update("INSERT INTO platform_login_identity (account_type, account_id, username) VALUES ('OPERATOR', ?, ?)",
                710001L, "00007301");
        doReturn("00007301", "00007302").when(usernames).next();
        String email = "persisted-registration@example.test";

        Long accountId = new TransactionTemplate(transactionManager).execute(outer -> {
            var account = registration.registerMallDeveloper(email, "test-only-hash");
            outer.setRollbackOnly();
            return account.id();
        });

        verify(usernames, times(2)).next();
        assertThat(jdbc.queryForObject("SELECT email FROM merchant_account WHERE id = ?", String.class, accountId))
                .isEqualTo(email);
        assertThat(jdbc.queryForObject("SELECT username FROM platform_login_identity WHERE account_type = 'MERCHANT' "
                + "AND account_id = ? AND verified_email = ?", String.class, accountId, email)).isEqualTo("00007302");
    }

    @Test
    void registrationRepositoryRollsBackAccountAndUsernameWhenVerifiedEmailConflicts() {
        String email = "already-verified-registration@example.test";
        jdbc.update("INSERT INTO platform_login_identity (account_type, account_id, username, verified_email) "
                + "VALUES ('OPERATOR', ?, ?, ?)", 710002L, "registration-email-owner", email);

        doReturn("00007303").when(usernames).next();
        assertThatThrownBy(() -> registration.registerMallDeveloper(email, "test-only-hash"))
                .isInstanceOfSatisfying(MerchantException.class,
                        failure -> assertThat(failure.getError()).isEqualTo(MerchantErrorCodeEnum.ACCOUNT_EXISTS));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM merchant_account WHERE email = ?", Integer.class, email))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM platform_login_identity WHERE username = ?",
                Integer.class, "00007303")).isZero();
    }

    @Test
    void exhaustedUsernameAllocationRollsBackTheAccount() {
        String username = "00007304";
        String email = "exhausted-registration@example.test";
        jdbc.update("INSERT INTO platform_login_identity (account_type, account_id, username) VALUES ('OPERATOR', ?, ?)",
                710003L, username);
        doReturn(username).when(usernames).next();

        assertThatThrownBy(() -> registration.registerMallDeveloper(email, "test-only-hash"))
                .isInstanceOfSatisfying(MerchantException.class,
                        failure -> assertThat(failure.getError()).isEqualTo(MerchantErrorCodeEnum.AUTH_UNAVAILABLE));

        verify(usernames, times(32)).next();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM merchant_account WHERE email = ?", Integer.class, email))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT account_type FROM platform_login_identity WHERE username = ?",
                String.class, username)).isEqualTo("OPERATOR");
    }

    @Test
    void unauthenticatedApplicationReturnsMerchantErrorBeforeParsingTheBody() throws Exception {
        mvc.perform(post(APPLICATIONS).contentType(APPLICATION_JSON).content("{"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E2002"));
        mvc.perform(merchant(get(APPLICATIONS), STORE))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("E2003"));
        mvc.perform(get(APPLICATIONS).header(AUTHORIZATION, LEGACY_TOKEN))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E2002"));
        mvc.perform(merchant(get(LEGACY), DEVELOPER))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E1002"));
    }

    @Test
    void invalidInputsAndMissingRoutesKeepMerchantErrorCodes() throws Exception {
        mvc.perform(merchant(post(APPLICATIONS), DEVELOPER).contentType(APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"));
        mvc.perform(merchant(post(APPLICATIONS), DEVELOPER).contentType(APPLICATION_JSON).content(APPLICATION))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"))
                .andExpect(jsonPath("$.info").value("提交标识不正确"));
        submit(DEVELOPER, UUID.randomUUID().toString(), APPLICATION.replace("https:", "ftp:"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"));
        mvc.perform(merchant(get(APPLICATIONS + "/unknown/path"), DEVELOPER))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E2004"));
        mvc.perform(merchant(get(APPLICATIONS).param("limit", "0"), DEVELOPER))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"));
        mvc.perform(get(OPS).header(AUTHORIZATION, admin()).param("limit", "0"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E1001"));
    }

    @Test
    void validatesNumericBoundsAtEachOnboardingApi() throws Exception {
        String admin = admin();
        mvc.perform(get(OPS + "/{id}", 0).header(AUTHORIZATION, admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E1001"));
        mvc.perform(get(OPS).param("afterId", "-1").header(AUTHORIZATION, admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E1001"));

        mvc.perform(merchant(get(APPLICATIONS + "/{id}", 0), DEVELOPER))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"))
                .andExpect(jsonPath("$.info").value("申请编号不正确"));
        mvc.perform(merchant(get(APPLICATIONS).param("limit", "101"), DEVELOPER))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"))
                .andExpect(jsonPath("$.info").value("分页参数不正确"));
        resubmit(0, 0).andExpect(status().isBadRequest()).andExpect(jsonPath("$.info").value("申请编号不正确"));

        mvc.perform(get(LEGACY + "/{id}", -1).header(AUTHORIZATION, LEGACY_TOKEN)
                        .header("X-Merchant-Actor-Id", "41"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E1001"));
        mvc.perform(get(LEGACY).param("limit", "101").header(AUTHORIZATION, LEGACY_TOKEN)
                        .header("X-Merchant-Actor-Id", "41"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E1001"));

        mvc.perform(get(OPS + "/{id}", 0))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E1002"));
        mvc.perform(get(APPLICATIONS + "/{id}", 0))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E2002"));
        mvc.perform(get(LEGACY + "/{id}", 0))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E1002"));
    }

    @Test
    void onboardingFieldValidationKeepsMerchantMessagesAndAuthorizationOrder() throws Exception {
        String submissionId = UUID.randomUUID().toString();
        String oversizedName = APPLICATION.replace("团一团测试商城", "商".repeat(101));
        submit(DEVELOPER, submissionId, oversizedName)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"))
                .andExpect(jsonPath("$.info").value("商城名称不能为空且长度不能超过 100"));
        submit(STORE, submissionId, oversizedName)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("E2003"));

        mvc.perform(merchant(post(APPLICATIONS + "/1/resubmit"), DEVELOPER)
                        .contentType(APPLICATION_JSON).content(APPLICATION))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2001"))
                .andExpect(jsonPath("$.info").value("缺少有效的申请资料版本"));

        String paddedName = APPLICATION.replace("团一团测试商城", " ".repeat(100) + "团一团测试商城  ");
        submit(DEVELOPER, submissionId, paddedName).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("团一团测试商城"));
    }

    @Test
    void readFailureAndUncertainWriteKeepDifferentMerchantErrors() throws Exception {
        long id = 991;
        doThrow(new DataAccessResourceFailureException("injected application lookup failure"))
                .when(applications).find(id, MallApplicationActorVO.developer(41), false);
        doThrow(new DataAccessResourceFailureException("injected application locking failure"))
                .when(applications).find(id, MallApplicationActorVO.developer(41), true);

        mvc.perform(merchant(get(APPLICATIONS + "/{id}", id), DEVELOPER))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("E2006"));
        resubmit(id, 0).andExpect(status().isGatewayTimeout()).andExpect(jsonPath("$.code").value("E2007"));
    }

    @Test
    void oldSubmissionKeyRemainsBoundToTheOriginalApplication() throws Exception {
        String browserId = UUID.randomUUID().toString();
        String backendKey = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO merchant_onboarding_submission (applicant_id, submission_id, idempotency_key)
                VALUES (41, ?, ?)
                """, browserId, backendKey);
        JsonNode existing = data(mvc.perform(post(LEGACY).header(AUTHORIZATION, LEGACY_TOKEN)
                .header("X-Merchant-Actor-Id", "41").header("Idempotency-Key", backendKey)
                .contentType(APPLICATION_JSON).content(LEGACY_APPLICATION)).andExpect(status().isOk()));
        long id = existing.path("id").asLong();

        mvc.perform(post(LEGACY).header(AUTHORIZATION, LEGACY_TOKEN)
                        .header("X-Merchant-Actor-Id", "41").header("Idempotency-Key", backendKey)
                        .contentType(APPLICATION_JSON).content(LEGACY_APPLICATION))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(id));
        submit(DEVELOPER, browserId, APPLICATION)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E2005"));
        mvc.perform(merchant(get(APPLICATIONS + "/{id}", id), OTHER_DEVELOPER).header("X-Merchant-Actor-Id", "41"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E2004"));
        mvc.perform(merchant(get(APPLICATIONS + "/{id}", id), DEVELOPER))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(id));
    }

    @Test
    void numericAccountCannotReadOrChangeHistoricalApplication() throws Exception {
        String registration = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO ops_mall_application (registration_id, applicant_id, mall_id, name, callback_url,
                    contact_name, contact_info, status, created_at, updated_at)
                VALUES (?, '41', 'legacy-market', '历史商城', 'https://legacy.example.test', '历史联系人',
                    'legacy@example.test', 'REJECTED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, registration);
        long id = jdbc.queryForObject("SELECT id FROM ops_mall_application WHERE registration_id = ?", Long.class,
                registration);
        mvc.perform(merchant(get(APPLICATIONS), DEVELOPER).param("afterId", Long.toString(id - 1)).param("limit", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[?(@.id == %s)]", id).isEmpty());
        mvc.perform(merchant(get(APPLICATIONS + "/{id}", id), DEVELOPER))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E2004"));
        resubmit(id, 0).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E2004"));
    }

    @Test
    void separateApplicantIdentitySourcesCannotReadUnprovenApplications() throws Exception {
        long legacyId = data(mvc.perform(post(LEGACY).header(AUTHORIZATION, LEGACY_TOKEN)
                        .header("X-Merchant-Actor-Id", "41").header("Idempotency-Key", "legacy-without-page-mapping")
                        .contentType(APPLICATION_JSON).content(LEGACY_APPLICATION))
                .andExpect(status().isOk())).path("id").asLong();
        mvc.perform(merchant(get(APPLICATIONS + "/{id}", legacyId), DEVELOPER))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E2004"));
        resubmit(legacyId, 0).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E2004"));

        long developerId = data(submit(DEVELOPER, UUID.randomUUID().toString(), APPLICATION)
                .andExpect(status().isOk())).path("id").asLong();
        mvc.perform(get(LEGACY + "/{id}", developerId).header(AUTHORIZATION, LEGACY_TOKEN)
                        .header("X-Merchant-Actor-Id", "41"))
                .andExpect(status().isNotFound());
    }

    @Test
    void concurrentFirstSubmissionsShareOneDurableKeyAndApplication() throws Exception {
        String browserId = UUID.randomUUID().toString();
        var workers = Executors.newFixedThreadPool(3);
        try {
            Callable<Long> submit = () ->
                    data(submit(DEVELOPER, browserId, APPLICATION).andExpect(status().isOk())).path("id").asLong();
            var ids = new HashSet<Long>();
            for (var reply : workers.invokeAll(List.of(submit, submit, submit))) {
                ids.add(reply.get());
            }
            assertThat(ids).hasSize(1);
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM merchant_onboarding_submission WHERE applicant_id = 41 AND submission_id = ?
                    """, Integer.class, browserId)).isEqualTo(1);
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void approvalAfterResubmissionAutomaticallyRegistersMallAndInstallsFirstOwner() throws Exception {
        jdbc.update("""
                INSERT INTO merchant_account (id, email, password_hash, role)
                VALUES (41, 'developer@example.test', 'test-only-hash', 'MALL_DEVELOPER')
                """);
        String browserId = UUID.randomUUID().toString();
        JsonNode submitted = data(submit(DEVELOPER, browserId, APPLICATION).andExpect(status().isOk()));
        long id = submitted.path("id").asLong();
        long initialVersion = submitted.path("version").asLong();
        String operator = admin();
        JsonNode rejected = data(mvc.perform(post(OPS + "/{id}/reject", id).header(AUTHORIZATION, operator)
                .contentType(APPLICATION_JSON).content("{\"version\":" + initialVersion + ",\"reason\":\"补充材料\"}"))
                .andExpect(status().isOk()));
        resubmit(id, initialVersion).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E2005"));
        JsonNode resubmitted = data(resubmit(id, rejected.path("version").asLong()).andExpect(status().isOk()));
        assertThat(resubmitted.path("id").asLong()).isEqualTo(id);
        assertThat(resubmitted.path("status").asText()).isEqualTo("PENDING_REVIEW");

        when(core.register(anyString(), isNull(), eq("团一团测试商城"), isNull()))
                .thenReturn(new MallRegistrationCredentialVO("7364195082", "test-only-core-token"));
        JsonNode approved = data(mvc.perform(post(OPS + "/{id}/approve", id).header(AUTHORIZATION, operator)
                .contentType(APPLICATION_JSON).content("{\"version\":" + resubmitted.path("version").asLong() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andExpect(jsonPath("$.data.status").value("ACTIVE")));
        String mallId = approved.path("mallId").asText();
        assertThat(mallId).isEqualTo("7364195082");
        assertThat(jdbc.queryForObject("SELECT owner_account_id FROM ops_developer_mall WHERE mall_id = ?", Long.class,
                mallId)).isEqualTo(41L);
        mvc.perform(merchant(get("/merchant/api/v1/developer-malls/{mallId}", mallId), DEVELOPER))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.owner").value(true));
        resubmit(id, approved.path("version").asLong()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E2005"));
    }

    private ResultActions submit(String bearer, String browserId, String payload) throws Exception {
        return mvc.perform(merchant(post(APPLICATIONS), bearer).header("X-Submission-Id", browserId)
                .contentType(APPLICATION_JSON).content(payload));
    }

    private ResultActions resubmit(long id, long version) throws Exception {
        String payload = ((ObjectNode) mapper.readTree(APPLICATION)).put("version", version).toString();
        return mvc.perform(merchant(post(APPLICATIONS + "/{id}/resubmit", id), DEVELOPER)
                .contentType(APPLICATION_JSON).content(payload));
    }

    private static MockHttpServletRequestBuilder merchant(MockHttpServletRequestBuilder request, String token) {
        return request.header(AUTHORIZATION, "Bearer " + token);
    }

    private String admin() throws Exception {
        return "Bearer " + data(mvc.perform(post("/ops/api/v1/auth/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"merchant-onboarding-admin\",\"password\":\"merchant-onboarding-test-password\"}"))
                .andExpect(status().isOk())).path("token").asText();
    }

    private JsonNode data(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }
}
