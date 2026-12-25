package groupbuy.ops.trigger.http;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import groupbuy.ops.cases.account.ops.IOpsSystemCaseService;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.trigger.http.exception.OpsExceptionAdvice;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.CACHE_CONTROL;
import static org.springframework.http.HttpHeaders.WWW_AUTHENTICATE;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpsSystemHttpTest {
    private final IOpsSystemCaseService system = mock(IOpsSystemCaseService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var auth = new OpsAuthController();
        var management = new OpsSystemController();
        var interceptor = new OpsSessionInterceptor();
        ReflectionTestUtils.setField(auth, "system", system);
        ReflectionTestUtils.setField(management, "system", system);
        ReflectionTestUtils.setField(interceptor, "system", system);
        mvc = MockMvcBuilders.standaloneSetup(auth, management)
                .setControllerAdvice(new OpsExceptionAdvice())
                .addMappedInterceptors(new String[]{"/ops/api/v1/system/**", "/ops/api/v1/auth/me", "/ops/api/v1/auth/logout"},
                        interceptor)
                .build();
    }

    @Test
    void loginReturnsCurrentSystemNavigationAndKeepsPrivateDataOutOfResponse() throws Exception {
        SessionIdentityVO user = new SessionIdentityVO(17L, "root", "管理员", 4L,
                Set.of(RoleCodeEnum.SUPER_ADMIN), List.of(
                new PermissionGrantVO("system", null, "系统管理", PermissionKindEnum.DIRECTORY, 1),
                new PermissionGrantVO("system:user", "system", "用户管理", PermissionKindEnum.MENU, 1),
                new PermissionGrantVO("system:user:list", "system:user", "查看用户", PermissionKindEnum.ACTION, 1)));
        when(system.login("root", "example-password"))
                .thenReturn(new IOpsSystemCaseService.Login("sample-token", user, "root@example.test"));

        mvc.perform(post("/ops/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"username\":\"root\",\"password\":\"example-password\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.token").value("sample-token"))
                .andExpect(jsonPath("$.data.user.id").value(17))
                .andExpect(jsonPath("$.data.user.email").value("root@example.test"))
                .andExpect(jsonPath("$.data.user.authVersion").doesNotExist())
                .andExpect(jsonPath("$.data.user.permissionCodes.length()").value(3))
                .andExpect(jsonPath("$.data.user.menus[0].children[0].code").value("system:user"))
                .andExpect(jsonPath("$.data.user.menus[0].children[0].children.length()").value(0));
    }

    @Test
    void missingSessionAndForbiddenOperationKeepTheirDistinctStatuses() throws Exception {
        when(system.current(null)).thenThrow(new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED));
        SessionIdentityVO actor = operator();
        when(system.current("sample-token")).thenReturn(actor);
        when(system.users(actor, 0, 20)).thenThrow(new OpsException(OpsErrorCodeEnum.FORBIDDEN));

        mvc.perform(get("/ops/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("E1002"));
        mvc.perform(get("/ops/api/v1/system/users").header(AUTHORIZATION, "Bearer sample-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("E1003"));
    }

    @Test
    void invalidRequestBodyIsRejectedAfterSessionValidation() throws Exception {
        when(system.current("sample-token")).thenReturn(operator());

        mvc.perform(put("/ops/api/v1/system/users/17/enabled").header(AUTHORIZATION, "Bearer sample-token")
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E1001"));
        verify(system).current("sample-token");
        verifyNoMoreInteractions(system);
    }

    @Test
    void expiredSessionTakesPriorityOverInvalidRequestBody() throws Exception {
        when(system.current("expired-token")).thenThrow(new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED));

        for (String body : List.of("", "{}", "{")) {
            mvc.perform(put("/ops/api/v1/system/users/17/enabled").header(AUTHORIZATION, "Bearer expired-token")
                            .contentType(APPLICATION_JSON).content(body))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(WWW_AUTHENTICATE, "Bearer"))
                    .andExpect(jsonPath("$.code").value("E1002"));
        }
    }

    @Test
    void roleAssignmentPassesValidatedOperatorTargetAndParsedRoles() throws Exception {
        SessionIdentityVO actor = operator();
        when(system.current("sample-token")).thenReturn(actor);

        mvc.perform(put("/ops/api/v1/system/users/17/roles").header(AUTHORIZATION, "Bearer sample-token")
                        .contentType(APPLICATION_JSON).content("{\"roles\":[\"OPERATOR\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        verify(system).current("sample-token");
        verify(system).assignRoles(actor, 17, Set.of(RoleCodeEnum.OPERATOR));
        verifyNoMoreInteractions(system);
    }

    @Test
    void invalidSystemUserIdsNeverReachTheUseCase() throws Exception {
        when(system.current("sample-token")).thenReturn(operator());

        for (var update : List.of(
                new UserUpdate(-1, "enabled", "{\"enabled\":true}"),
                new UserUpdate(0, "password", "{\"password\":\"example-password\"}"),
                new UserUpdate(0, "roles", "{\"roles\":[\"OPERATOR\"]}"))) {
            mvc.perform(put("/ops/api/v1/system/users/{id}/{action}", update.userId(), update.action())
                            .header(AUTHORIZATION, "Bearer sample-token")
                            .contentType(APPLICATION_JSON).content(update.body()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("E1001"));
        }
        verify(system, times(3)).current("sample-token");
        verifyNoMoreInteractions(system);
    }

    @Test
    void rejectsInvalidCursorAndPageSizeBeforeCallingTheUseCase() throws Exception {
        when(system.current("sample-token")).thenReturn(operator());

        for (String resource : List.of("users", "audit-logs")) {
            for (var page : List.of(new Page(-1, 20), new Page(0, 0), new Page(0, 101))) {
                mvc.perform(get("/ops/api/v1/system/{resource}", resource)
                                .header(AUTHORIZATION, "Bearer sample-token")
                                .param("afterId", Long.toString(page.afterId()))
                                .param("limit", Integer.toString(page.limit())))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("E1001"));
            }
        }
        verify(system, times(6)).current("sample-token");
        verifyNoMoreInteractions(system);
    }

    @Test
    void expiredSessionTakesPriorityOverInvalidPathAndQueryParameters() throws Exception {
        when(system.current("expired-token")).thenThrow(new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED));

        mvc.perform(put("/ops/api/v1/system/users/0/enabled").header(AUTHORIZATION, "Bearer expired-token")
                        .contentType(APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E1002"));
        mvc.perform(get("/ops/api/v1/system/users").header(AUTHORIZATION, "Bearer expired-token")
                        .param("limit", "101"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E1002"));
    }

    @Test
    void unexpectedFailureLogsBusinessIdsAndSanitizedCauseChain() throws Exception {
        SessionIdentityVO actor = operator();
        when(system.current("sample-token")).thenReturn(actor);
        var failure = new IllegalStateException("private SQL detail",
                new IllegalArgumentException("private payload detail"));
        failure.addSuppressed(new IllegalStateException("private compensation detail"));
        doThrow(failure).when(system).setEnabled(actor, 23, true);

        Logger logger = (Logger) LoggerFactory.getLogger(OpsExceptionAdvice.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            mvc.perform(put("/ops/api/v1/system/users/23/enabled").header(AUTHORIZATION, "Bearer sample-token")
                            .contentType(APPLICATION_JSON).content("{\"enabled\":true}"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("E1000"))
                    .andExpect(jsonPath("$.info").value("系统处理失败"));

            assertThat(appender.list).hasSize(1);
            var event = appender.list.get(0);
            assertThat(event.getFormattedMessage()).contains("setEnabled", "actorId=17", "targetUserId=23");
            assertThat(event.getThrowableProxy()).isNotNull();
            assertThat(ThrowableProxyUtil.asString(event.getThrowableProxy()))
                    .contains("IllegalStateException", "IllegalArgumentException", "Caused by", "Suppressed",
                            "unexpectedFailureLogsBusinessIdsAndSanitizedCauseChain")
                    .doesNotContain("private SQL detail", "private payload detail", "private compensation detail",
                            "sample-token");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    private record UserUpdate(long userId, String action, String body) {
    }

    private record Page(long afterId, int limit) {
    }

    private static SessionIdentityVO operator() {
        return new SessionIdentityVO(17L, "root", "管理员", 4L, Set.of(RoleCodeEnum.SUPER_ADMIN), List.of());
    }
}
