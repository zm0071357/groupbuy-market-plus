package groupbuy.ops;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
        "spring.sql.init.schema-locations=classpath:db/migration/2026-12-04-1-ops-system.sql",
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
