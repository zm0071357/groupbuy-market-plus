package groupbuy.ops.trigger.http;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import cn.dev33.satoken.spring.SaTokenContextRegister;
import cn.dev33.satoken.stp.StpInterface;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.application.SystemManagementService;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.PermissionKind;
import groupbuy.ops.domain.system.RoleCode;
import groupbuy.ops.domain.system.SessionIdentity;
import groupbuy.ops.domain.system.UserSummary;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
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

/** 通过 HTTP 路由检查会话版本、授权以及接口错误上下文。 */
class OpsSystemHttpTest {

    private static final String BASE = "/ops/api/v1";
    private static final String LOGIN_PASSWORD = "local-test-password";
    private static final SessionIdentity ADMIN = new SessionIdentity(11, "admin", "后台管理员", 3,
            Set.of(RoleCode.SUPER_ADMIN), List.of(new PermissionGrant("system:user:create", null, "创建用户", PermissionKind.ACTION, 1)));
    private static final SessionIdentity DEVELOPER = new SessionIdentity(22, "developer", "开发者", 8,
            Set.of(RoleCode.DEVELOPER), List.of());

    private final ObjectMapper mapper = new ObjectMapper();
    private AnnotationConfigWebApplicationContext context;
    private SaTokenConfig previousConfig;
    private StpInterface previousStpInterface;
    private SaTokenDao previousDao;
    private SystemManagementService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        previousConfig = SaManager.getConfig();
        previousStpInterface = SaManager.getStpInterface();
        previousDao = SaManager.getSaTokenDao();

        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(HttpTestConfig.class);
        context.refresh();
        service = context.getBean(SystemManagementService.class);
        SaManager.setConfig(new SaTokenConfig().setTokenName("Authorization").setTokenPrefix("Bearer")
                .setIsReadHeader(true).setIsReadCookie(false).setIsReadBody(false)
                .setIsShare(false).setIsLog(false));
        SaManager.setStpInterface(context.getBean(StpInterface.class));
        SaManager.setSaTokenDao(new SaTokenDaoDefaultImpl());
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilter(new SaTokenContextRegister().saTokenContextFilterForServlet().getFilter())
                .build();
    }

    @AfterEach
    void tearDown() {
        SaManager.setConfig(previousConfig);
        SaManager.setStpInterface(previousStpInterface);
        SaManager.setSaTokenDao(previousDao);
        context.close();
    }

    @Test
    void expiredAuthorizationVersionAndDisabledAccountRevokeTokens() throws Exception {
        when(service.login("developer", LOGIN_PASSWORD)).thenReturn(DEVELOPER);
        when(service.session(22L)).thenReturn(DEVELOPER);
        String original = login("developer");

        mvc.perform(get(BASE + "/auth/me").header("Authorization", bearer(original)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles[0]").value("DEVELOPER"))
                .andExpect(jsonPath("$.data.username").value("developer"))
                .andExpect(jsonPath("$.data.authVersion").doesNotExist());

        when(service.session(22L)).thenReturn(new SessionIdentity(22, "developer", "开发者", 9,
                Set.of(RoleCode.OPERATOR), List.of()));
        mvc.perform(get(BASE + "/auth/me").header("Authorization", bearer(original)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(OpsError.UNAUTHENTICATED.getCode()));

        when(service.login("developer", LOGIN_PASSWORD)).thenReturn(DEVELOPER);
        String another = login("developer");
        when(service.session(22L)).thenThrow(new OpsException(OpsError.UNAUTHENTICATED));
        mvc.perform(get(BASE + "/auth/me").header("Authorization", bearer(another)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void systemWriteUsesTrustedActorAndChecksPermissionAtTheRoute() throws Exception {
        when(service.login("developer", LOGIN_PASSWORD)).thenReturn(DEVELOPER);
        when(service.session(22L)).thenReturn(DEVELOPER);
        when(service.login("admin", LOGIN_PASSWORD)).thenReturn(ADMIN);
        when(service.session(11L)).thenReturn(ADMIN);
        when(service.createUser(11L, "staff", "内部用户", LOGIN_PASSWORD, Set.of(RoleCode.DEVELOPER)))
                .thenReturn(new UserSummary(33, "staff", "内部用户", true, Set.of(RoleCode.DEVELOPER)));

        String request = """
                {"username":"staff","displayName":"内部用户","password":"local-test-password","roles":["DEVELOPER"]}
                """;
        mvc.perform(post(BASE + "/system/users").contentType(APPLICATION_JSON).content(request))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(BASE + "/system/users").header("Authorization", bearer(login("developer")))
                        .contentType(APPLICATION_JSON).content(request))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(OpsError.FORBIDDEN.getCode()));
        verify(service, never()).createUser(anyLong(), anyString(), anyString(), anyString(), anySet());

        mvc.perform(post(BASE + "/system/users").header("Authorization", bearer(login("admin")))
                        .contentType(APPLICATION_JSON).content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.id").value(33))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void logoutInvalidatesOnlyTheCurrentToken() throws Exception {
        when(service.login("developer", LOGIN_PASSWORD)).thenReturn(DEVELOPER);
        when(service.session(22L)).thenReturn(DEVELOPER);
        String first = login("developer");
        String second = login("developer");

        mvc.perform(post(BASE + "/auth/logout").header("Authorization", bearer(first)))
                .andExpect(status().isOk());
        verify(service).logout(22L);
        mvc.perform(get(BASE + "/auth/me").header("Authorization", bearer(first)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/auth/me").header("Authorization", bearer(second)))
                .andExpect(status().isOk());
    }

    @Test
    void unknownRoleIsRejectedByWriteEndpoint() throws Exception {
        when(service.login("admin", LOGIN_PASSWORD)).thenReturn(ADMIN);
        when(service.session(11L)).thenReturn(new SessionIdentity(11, "admin", "后台管理员", 3,
                Set.of(RoleCode.SUPER_ADMIN), List.of(new PermissionGrant("system:user:assign-role", null,
                "分配角色", PermissionKind.ACTION, 1))));

        mvc.perform(put(BASE + "/system/users/33/roles").header("Authorization", bearer(login("admin")))
                        .contentType(APPLICATION_JSON).content("{\"roles\":[\"UNKNOWN\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(OpsError.INVALID_PARAMETER.getCode()));
        verify(service, never()).assignRoles(anyLong(), anyLong(), anySet());
    }

    private String login(String username) throws Exception {
        String response = mvc.perform(post(BASE + "/auth/login").contentType(APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new LoginForm(username, LOGIN_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        JsonNode data = mapper.readTree(response).path("data");
        return data.path("token").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record LoginForm(String username, String password) {}

    @TestConfiguration
    @EnableWebMvc
    @Import({OpsAuthController.class, OpsSystemController.class, OpsExceptionAdvice.class,
            OpsWebSecurityConfig.class, OpsAuthorization.class})
    static class HttpTestConfig {

        @Bean
        SystemManagementService systemManagementService() {
            return mock(SystemManagementService.class);
        }
    }
}
