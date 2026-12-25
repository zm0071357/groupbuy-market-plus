package groupbuy.ops.cases.account.ops;

import groupbuy.ops.cases.account.ops.impl.OpsSystemCaseService;
import groupbuy.ops.cases.account.ops.IOpsSystemCaseService;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.account.ops.adapter.port.IOpsSessionPort;
import groupbuy.ops.domain.account.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.domain.account.ops.service.ISystemManagementService;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpsSystemCaseServiceTest {

    private static final long USER_ID = 17L;
    private static final String TOKEN = "test-operator-session";
    private final ISystemManagementService domain = mock(ISystemManagementService.class);
    private final IOpsSessionPort sessions = mock(IOpsSessionPort.class);
    private final IOpsSystemCaseService useCases = new OpsSystemCaseService();

    @BeforeEach
    void injectDependencies() {
        ReflectionTestUtils.setField(useCases, "system", domain);
        ReflectionTestUtils.setField(useCases, "sessions", sessions);
        ReflectionTestUtils.setField(useCases, "loginIdentities", mock(IPlatformLoginRepository.class));
    }

    @Test
    void sessionRejectedByDomainIsRevokedWithoutRefreshing() {
        givenIssuedSession();
        when(domain.session(USER_ID, 8)).thenThrow(new OpsException(OpsErrorCodeEnum.UNAUTHENTICATED));

        assertEquals(OpsErrorCodeEnum.UNAUTHENTICATED, assertThrows(OpsException.class, () -> useCases.current(TOKEN)).getError());
        verify(sessions).revoke(TOKEN);
        verify(sessions, never()).touch(TOKEN);
    }

    @Test
    void roleChangeKeepsSessionAndNextRequestUsesNewGrants() {
        givenIssuedSession();
        SessionIdentityVO administrator = identity(8, RoleCodeEnum.SUPER_ADMIN, "system:user:list");
        SessionIdentityVO operator = identity(8, RoleCodeEnum.OPERATOR, "activity:read");
        when(domain.session(USER_ID, 8)).thenReturn(administrator, operator);
        when(domain.listUsers(operator, 0, 10)).thenThrow(new OpsException(OpsErrorCodeEnum.FORBIDDEN));

        useCases.users(useCases.current(TOKEN), 0, 10);
        assertEquals(OpsErrorCodeEnum.FORBIDDEN,
                assertThrows(OpsException.class, () -> useCases.users(useCases.current(TOKEN), 0, 10)).getError());
        verify(domain).listUsers(administrator, 0, 10);
        verify(domain).listUsers(operator, 0, 10);
        verify(sessions, times(2)).touch(TOKEN);
        verify(sessions, never()).revoke(TOKEN);
    }

    @Test
    void sessionViewFiltersUnreleasedPermissions() {
        var actor = new SessionIdentityVO(USER_ID, "tester", "测试用户", 8,
                Set.of(RoleCodeEnum.SUPER_ADMIN), List.of(
                new PermissionGrantVO("system:user:list", null, "查询用户", PermissionKindEnum.ACTION, 1),
                new PermissionGrantVO("campaign:review", null, "审核大促", PermissionKindEnum.ACTION, 2)));

        assertEquals(List.of("system:user:list"),
                useCases.sessionView(actor).permissions().stream().map(PermissionGrantVO::code).toList());
        assertEquals(2, actor.permissions().size());
    }

    private void givenIssuedSession() {
        when(sessions.find(TOKEN)).thenReturn(Optional.of(new IOpsSessionPort.OpsSessionRefVO(USER_ID, 8)));
    }

    private SessionIdentityVO identity(long version, RoleCodeEnum role, String permission) {
        return new SessionIdentityVO(USER_ID, "tester", "测试用户", version, Set.of(role),
                List.of(new PermissionGrantVO(permission, null, "测试权限", PermissionKindEnum.ACTION, 0)));
    }
}
