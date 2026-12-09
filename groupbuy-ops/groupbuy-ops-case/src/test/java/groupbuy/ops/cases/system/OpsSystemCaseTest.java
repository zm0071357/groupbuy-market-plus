package groupbuy.ops.cases.system;

import groupbuy.ops.cases.system.impl.OpsSystemCaseImpl;
import groupbuy.ops.domain.system.model.valobj.PermissionGrant;
import groupbuy.ops.domain.system.model.valobj.PermissionKind;
import groupbuy.ops.domain.system.model.valobj.RoleCode;
import groupbuy.ops.domain.system.model.valobj.SessionIdentity;
import groupbuy.ops.domain.system.adapter.port.SessionPort;
import groupbuy.ops.domain.identity.adapter.repository.PlatformLoginRepository;
import groupbuy.ops.domain.system.service.ISystemManagementService;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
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

class OpsSystemCaseTest {

    private static final long USER_ID = 17L;
    private static final String TOKEN = "test-operator-session";
    private final ISystemManagementService domain = mock(ISystemManagementService.class);
    private final SessionPort sessions = mock(SessionPort.class);
    private final IOpsSystemCase useCases = new OpsSystemCaseImpl();

    @BeforeEach
    void injectDependencies() {
        ReflectionTestUtils.setField(useCases, "system", domain);
        ReflectionTestUtils.setField(useCases, "sessions", sessions);
        ReflectionTestUtils.setField(useCases, "loginIdentities", mock(PlatformLoginRepository.class));
    }

    @Test
    void sessionRejectedByDomainIsRevokedWithoutRefreshing() {
        givenIssuedSession();
        when(domain.session(USER_ID, 8)).thenThrow(new OpsException(OpsError.UNAUTHENTICATED));

        assertEquals(OpsError.UNAUTHENTICATED, assertThrows(OpsException.class, () -> useCases.current(TOKEN)).getError());
        verify(sessions).revoke(TOKEN);
        verify(sessions, never()).touch(TOKEN);
    }

    @Test
    void roleChangeKeepsSessionAndNextRequestUsesNewGrants() {
        givenIssuedSession();
        when(domain.session(USER_ID, 8))
                .thenReturn(identity(8, RoleCode.SUPER_ADMIN, "system:user:list"),
                        identity(8, RoleCode.OPERATOR, "activity:read"));

        useCases.users(useCases.current(TOKEN), 0, 10);
        assertEquals(OpsError.FORBIDDEN,
                assertThrows(OpsException.class, () -> useCases.users(useCases.current(TOKEN), 0, 10)).getError());
        verify(domain).listUsers(0, 10);
        verify(sessions, times(2)).touch(TOKEN);
        verify(sessions, never()).revoke(TOKEN);
    }

    @Test
    void sessionViewFiltersUnreleasedPermissions() {
        var actor = new SessionIdentity(USER_ID, "tester", "测试用户", 8,
                Set.of(RoleCode.SUPER_ADMIN), List.of(
                new PermissionGrant("system:user:list", null, "查询用户", PermissionKind.ACTION, 1),
                new PermissionGrant("campaign:review", null, "审核大促", PermissionKind.ACTION, 2)));

        assertEquals(List.of("system:user:list"),
                useCases.sessionView(actor).permissions().stream().map(PermissionGrant::code).toList());
        assertEquals(2, actor.permissions().size());
    }

    private void givenIssuedSession() {
        when(sessions.find(TOKEN)).thenReturn(Optional.of(new SessionPort.SessionRef(USER_ID, 8)));
    }

    private SessionIdentity identity(long version, RoleCode role, String permission) {
        return new SessionIdentity(USER_ID, "tester", "测试用户", version, Set.of(role),
                List.of(new PermissionGrant(permission, null, "测试权限", PermissionKind.ACTION, 0)));
    }
}
