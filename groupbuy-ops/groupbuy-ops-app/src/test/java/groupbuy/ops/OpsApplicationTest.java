package groupbuy.ops;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.campaign.CampaignProductPort;
import groupbuy.ops.domain.configuration.CoreConfigurationPort;
import groupbuy.ops.domain.system.SystemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 从实际 HTTP 入口走通账号、授权、数据库迁移和会话撤销。 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:groupbuy_ops_application;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.redis.host=127.0.0.1",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/migration/2026-12-04-1-ops-system.sql,"
                + "classpath:db/migration/2026-12-04-2-ops-parameter-config.sql,"
                + "classpath:db/migration/2026-12-07-1-mall-onboarding.sql,"
                + "classpath:db/migration/2026-12-07-2-platform-campaign.sql,"
                + "classpath:db/migration/2026-12-07-3-ops-platform-permissions.sql",
        "groupbuy.ops.campaign-job-enabled=false",
        "groupbuy.ops.merchant-service-token=campaign-test-service-only-token-at-least-32-bytes",
        "groupbuy.ops.bootstrap.username=test-admin",
        "groupbuy.ops.bootstrap.password=local-admin-test-password"
})
@Import(OpsApplicationTest.TestSessionStore.class)
class OpsApplicationTest {

    private static final String BASE = "/ops/api/v1";
    private static final String STAFF_PASSWORD = "local-staff-test-password";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private SystemRepository repository;

    @MockBean
    private CoreConfigurationPort core;

    @MockBean
    private CampaignProductPort campaignProduct;

    @Test
    void rejectsUnauthenticatedMerchantServiceRequests() throws Exception {
        mvc.perform(get("/internal/merchant/v1/campaigns"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E1002"));
    }

    @Test
    void approvedCampaignKeepsSubmissionScopedToTheSubmittingShop() throws Exception {
        String admin = login("test-admin", "local-admin-test-password");
        when(core.listMalls("", 100)).thenReturn(List.of(
                new CoreConfigurationPort.Mall("mall-a", "商城 A", true, "https://a.example/callback"),
                new CoreConfigurationPort.Mall("mall-b", "商城 B", true, "https://b.example/callback")));
        java.time.Instant now = java.time.Instant.now();
        String body = mapper.writeValueAsString(Map.of("name", "双十一拼团节", "mallIds", List.of("mall-a", "mall-b"),
                "registrationStart", now.minusSeconds(60).toString(), "registrationEnd", now.plusSeconds(120).toString(),
                "startTime", now.plusSeconds(180).toString(), "endTime", now.plusSeconds(3600).toString(),
                "targetCount", 3, "validMinutes", 30, "rules", "每人限参一次"));
        String created = mvc.perform(post(BASE + "/campaigns").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();
        long campaignId = mapper.readTree(created).path("data").path("id").asLong();
        mvc.perform(post(BASE + "/campaigns/{id}/publish", campaignId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        mvc.perform(put(BASE + "/campaigns/{id}", campaignId).header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        String merchantAuth = "Bearer campaign-test-service-only-token-at-least-32-bytes";
        String submitted = mvc.perform(post("/internal/merchant/v1/campaigns/{id}/submissions", campaignId)
                        .header(HttpHeaders.AUTHORIZATION, merchantAuth).header("X-Merchant-Actor-Id", "seller-a")
                        .header("X-Merchant-Mall-Id", "mall-a").header("X-Merchant-Shop-Id", "same-shop")
                        .contentType(APPLICATION_JSON).content("{\"goodsId\":\"sku-1\",\"memberPrice\":9.90}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        long submissionId = mapper.readTree(submitted).path("data").path("id").asLong();
        mvc.perform(get(BASE + "/dashboard").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.pendingSubmissions").value(1));
        mvc.perform(post(BASE + "/campaign-submissions/{id}/approve", submissionId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("APPROVED"));
        mvc.perform(get("/internal/merchant/v1/campaign-submissions/{id}", submissionId)
                        .header(HttpHeaders.AUTHORIZATION, merchantAuth).header("X-Merchant-Actor-Id", "seller-b")
                        .header("X-Merchant-Mall-Id", "mall-b").header("X-Merchant-Shop-Id", "same-shop"))
                .andExpect(status().isNotFound());
    }

    @Test
    void accountWriteAndAuditRollBackTogether() {
        String username = "rollback-test";
        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> repository.writeInTransaction(() -> {
            repository.lockAdministration();
            repository.insertUser(username, "回滚测试", "test-hash");
            repository.appendAudit(0L, "CREATE_USER", username, "SUCCESS");
            throw new IllegalStateException("模拟账号写入后的异常");
        }));

        assertEquals("模拟账号写入后的异常", failure.getMessage());
        assertFalse(repository.findUserByUsername(username).isPresent());
        assertFalse(repository.listAudits(0L, 100).stream().anyMatch(entry -> username.equals(entry.target())));
    }

    @Test
    void bootstrapAdministratorCanGrantRoleAndRoleChangesRevokeExistingSession() throws Exception {
        String admin = login("test-admin", "local-admin-test-password");
        String account = mvc.perform(post(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content(mapper.writeValueAsString(Map.of(
                                "username", "developer-test", "displayName", "开发者",
                                "password", STAFF_PASSWORD, "roles", List.of("DEVELOPER")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        long userId = mapper.readTree(account).path("data").path("id").asLong();
        String developer = login("developer-test", STAFF_PASSWORD);
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles[0]").value("DEVELOPER"));
        mvc.perform(get(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, developer))
                .andExpect(status().isForbidden());

        mvc.perform(put(BASE + "/system/users/" + userId + "/roles").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(APPLICATION_JSON).content("{\"roles\":[\"OPERATOR\"]}"))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, developer))
                .andExpect(status().isUnauthorized());

        String operator = login("developer-test", STAFF_PASSWORD);
        mvc.perform(get(BASE + "/auth/me").header(HttpHeaders.AUTHORIZATION, operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles[0]").value("OPERATOR"));
        mvc.perform(get(BASE + "/system/audit-logs").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk());
    }

    @Test
    void deployedParameterGrantsPermitProfileEditingAndProtectSensitiveOperations() throws Exception {
        String admin = login("test-admin", "local-admin-test-password");
        var mall = new CoreConfigurationPort.Mall("mall-a", "测试商城", true, "https://mall.example.com/notify");
        when(core.listMalls("", 20)).thenReturn(List.of(mall));
        when(core.listParameters()).thenReturn(List.of(new CoreConfigurationPort.Parameter("cutRange", "100")));

        for (String role : List.of("DEVELOPER", "OPERATOR")) {
            String username = "config-" + role.toLowerCase(java.util.Locale.ROOT);
            mvc.perform(post(BASE + "/system/users").header(HttpHeaders.AUTHORIZATION, admin)
                            .contentType(APPLICATION_JSON).content(mapper.writeValueAsString(Map.of(
                                    "username", username, "displayName", "参数配置操作员",
                                    "password", STAFF_PASSWORD, "roles", List.of(role)))))
                    .andExpect(status().isOk());
            String staff = login(username, STAFF_PASSWORD);
            mvc.perform(get(BASE + "/config/malls").header(HttpHeaders.AUTHORIZATION, staff))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].mallId").value("mall-a"));
            mvc.perform(put(BASE + "/config/malls/mall-a/profile").header(HttpHeaders.AUTHORIZATION, staff)
                            .contentType(APPLICATION_JSON)
                            .content("{\"name\":\"修改后的商城\",\"callbackUrl\":\"https://mall.example.com/updated\"}"))
                    .andExpect(status().isOk());
            mvc.perform(get(BASE + "/config/dcc").header(HttpHeaders.AUTHORIZATION, staff))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].key").value("cutRange"));
            mvc.perform(put(BASE + "/config/dcc/cutRange").header(HttpHeaders.AUTHORIZATION, staff)
                            .contentType(APPLICATION_JSON).content("{\"value\":\"70\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(BASE + "/config/malls/mall-a/rotate-credential").header(HttpHeaders.AUTHORIZATION, staff))
                    .andExpect(status().isForbidden());
        }

        verify(core, never()).updateParameter(anyString(), anyString());
        verify(core, never()).rotateMallCredential(anyString());
        when(core.rotateMallCredential("mall-a")).thenReturn(new CoreConfigurationPort.Credential("mall-a", "fixture-credential"));
        mvc.perform(post(BASE + "/config/malls/mall-a/rotate-credential").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.data.token").value("fixture-credential"));
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post(BASE + "/auth/login").contentType(APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(response).path("data").path("token").asText();
    }

    @TestConfiguration
    static class TestSessionStore {
        @Bean
        @Primary
        SaTokenDao testSaTokenDao() {
            return new SaTokenDaoDefaultImpl();
        }
    }
}
