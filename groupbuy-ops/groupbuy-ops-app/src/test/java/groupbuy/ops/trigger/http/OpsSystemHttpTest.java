package groupbuy.ops.trigger.http;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import cn.dev33.satoken.spring.SaTokenContextRegister;
import cn.dev33.satoken.stp.StpInterface;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.system.service.SystemManagementService;
import groupbuy.ops.domain.configuration.service.ParameterConfigurationService;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Credential;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Parameter;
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
    private ParameterConfigurationService configuration;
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
        configuration = context.getBean(ParameterConfigurationService.class);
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

    @Test
    void developerCanMaintainMallProfileAndReadDccButCannotUseAdminActions() throws Exception {
        SessionIdentity developer = new SessionIdentity(22, "developer", "开发者", 8, Set.of(RoleCode.DEVELOPER),
                List.of(new PermissionGrant("config:mall:update", null, "修改商城资料", PermissionKind.ACTION, 1),
                        new PermissionGrant("config:dcc:list", null, "查询全局参数", PermissionKind.ACTION, 2)));
        when(service.login("developer", LOGIN_PASSWORD)).thenReturn(developer);
        when(service.session(22L)).thenReturn(developer);
        when(configuration.listParameters(22L)).thenReturn(List.of(new Parameter("cutRange", "100")));
        String token = bearer(login("developer"));

        mvc.perform(put(BASE + "/config/malls/mall-1/profile").header("Authorization", token)
                        .contentType(APPLICATION_JSON).content("""
                                {"name":"商户一","callbackUrl":"https://mall.example/notify"}
                                """))
                .andExpect(status().isOk());
        verify(configuration).updateMallProfile(22L, "mall-1", "商户一", "https://mall.example/notify");

        mvc.perform(get(BASE + "/config/dcc").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].key").value("cutRange"));
        mvc.perform(put(BASE + "/config/malls/mall-1/enabled").header("Authorization", token)
                        .contentType(APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/config/malls/mall-1/rotate-credential").header("Authorization", token))
                .andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/config/dcc/cutRange").header("Authorization", token)
                        .contentType(APPLICATION_JSON).content("{\"value\":\"30\"}"))
                .andExpect(status().isForbidden());
        verify(configuration, never()).setMallEnabled(22L, "mall-1", false);
        verify(configuration, never()).rotateMallCredential(22L, "mall-1");
        verify(configuration, never()).updateParameter(22L, "cutRange", "30");
    }

    @Test
    void credentialResponseMustNotBeCachedAndUnconfirmedWriteHasOwnStatus() throws Exception {
        SessionIdentity admin = new SessionIdentity(11, "admin", "管理员", 3, Set.of(RoleCode.SUPER_ADMIN),
                List.of(new PermissionGrant("config:mall:rotate-credential", null, "轮换凭证", PermissionKind.ACTION, 1),
                        new PermissionGrant("config:dcc:update", null, "修改全局参数", PermissionKind.ACTION, 2)));
        when(service.login("admin", LOGIN_PASSWORD)).thenReturn(admin);
        when(service.session(11L)).thenReturn(admin);
        when(configuration.rotateMallCredential(11L, "mall-1"))
                .thenReturn(new Credential("mall-1", "fixture-credential"));
        when(configuration.updateParameter(11L, "cutRange", "30"))
                .thenThrow(new OpsException(OpsError.CORE_WRITE_UNCERTAIN));
        String token = bearer(login("admin"));

        mvc.perform(post(BASE + "/config/malls/mall-1/rotate-credential").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.token").value("fixture-credential"));
        mvc.perform(put(BASE + "/config/dcc/cutRange").header("Authorization", token)
                        .contentType(APPLICATION_JSON).content("{\"value\":\"30\"}"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value(OpsError.CORE_WRITE_UNCERTAIN.getCode()));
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
    @Import({OpsAuthController.class, OpsSystemController.class, ParameterConfigurationController.class, OpsExceptionAdvice.class,
            OpsWebSecurityConfig.class, OpsAuthorization.class})
    static class HttpTestConfig {

        @Bean
        SystemManagementService systemManagementService() {
            return mock(SystemManagementService.class);
        }

        @Bean
        ParameterConfigurationService parameterConfigurationService() {
            return mock(ParameterConfigurationService.class);
        }
    }
}
