package groupbuy.ops.domain.system.service;

import groupbuy.ops.domain.system.OpsUser;
import groupbuy.ops.domain.system.PasswordHasher;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.PermissionKind;
import groupbuy.ops.domain.system.RoleCode;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemManagementServiceTest {
    private static final long ADMIN = 1;
    private static final long DEVELOPER = 2;
    private static final String PASSWORD = "valid-ops-password";
    private static final String HASH = "hash";

    private final SystemRepository repository = mock(SystemRepository.class);
    private final PasswordHasher passwordHasher = mock(PasswordHasher.class);
    private final SystemManagementService service = new SystemManagementService(repository, passwordHasher);

    @BeforeEach
    void prepare() {
        when(repository.writeInTransaction(any()))
                .thenAnswer(call -> call.<Supplier<?>>getArgument(0).get());
        when(repository.readInTransaction(any()))
                .thenAnswer(call -> call.<Supplier<?>>getArgument(0).get());
        when(repository.findUser(ADMIN)).thenReturn(Optional.of(adminUser(true)));
        when(repository.findUser(DEVELOPER)).thenReturn(Optional.of(developerUser(true)));
    }

    @Test
    void cannotDisableOrDemoteTheLastEnabledAdministrator() {
        when(repository.countEnabledSuperAdmins()).thenReturn(1L);
        grant(ADMIN, "system:user:enable", "system:user:assign-role");

        assertThat(assertThrows(OpsException.class, () -> service.setEnabled(ADMIN, ADMIN, false)).getError())
                .isEqualTo(OpsError.CONFLICT);
        assertThat(assertThrows(OpsException.class,
                () -> service.assignRoles(ADMIN, ADMIN, Set.of(RoleCode.OPERATOR))).getError())
                .isEqualTo(OpsError.CONFLICT);
        verify(repository, never()).updateEnabled(ADMIN, false);
        verify(repository, never()).replaceRoles(ADMIN, Set.of(RoleCode.OPERATOR));
    }

    @Test
    void rechecksPermissionWhileHoldingTheAdministrationGuard() {
        when(repository.permissions(DEVELOPER)).thenReturn(List.of());
        assertThat(assertThrows(OpsException.class,
                () -> service.setEnabled(DEVELOPER, ADMIN, false)).getError()).isEqualTo(OpsError.FORBIDDEN);
        InOrder order = inOrder(repository);
        order.verify(repository).lockAdministration();
        order.verify(repository).permissions(DEVELOPER);
        verify(repository, never()).updateEnabled(ADMIN, false);
    }

    @Test
    void createsOperatorWithPasswordHashAndAuditsTheActingUser() {
        String minimumPassword = "Abc123";
        grant(ADMIN, "system:user:create", "system:user:assign-role");
        when(repository.findUserByUsername("new-operator")).thenReturn(Optional.empty());
        when(passwordHasher.encode(minimumPassword)).thenReturn(HASH);
        when(repository.insertUser("new-operator", "新运营", HASH)).thenReturn(3L);
        when(repository.findUser(3L)).thenReturn(Optional.of(new OpsUser(3L, "new-operator", "新运营",
                HASH, true, 1, Set.of(RoleCode.OPERATOR))));

        assertThat(service.createUser(ADMIN, "new-operator", "新运营", minimumPassword, Set.of(RoleCode.OPERATOR)).roles())
                .containsExactly(RoleCode.OPERATOR);
        InOrder order = inOrder(repository);
        order.verify(repository).insertUser("new-operator", "新运营", HASH);
        order.verify(repository).replaceRoles(3L, Set.of(RoleCode.OPERATOR));
        order.verify(repository).appendAudit(ADMIN, "CREATE_USER", "3", "SUCCESS");
    }

    @Test
    void authenticatesEnabledAccountWithItsSessionVersionAndEffectivePermissions() {
        grant(DEVELOPER, "config:list");
        when(repository.findUserByUsername("dev")).thenReturn(Optional.of(developerUser(true)));
        when(passwordHasher.matches(PASSWORD, HASH)).thenReturn(true);

        var identity = service.login("dev", PASSWORD);
        assertThat(identity.id()).isEqualTo(DEVELOPER);
        assertThat(identity.authVersion()).isEqualTo(5);
        assertThat(identity.permissions()).extracting(PermissionGrant::code).containsExactly("config:list");
        verify(repository, never()).appendAudit(DEVELOPER, "LOGIN", "dev", "SUCCESS");
        service.recordLoginSuccess(identity);
        verify(repository).appendAudit(DEVELOPER, "LOGIN", "dev", "SUCCESS");

        when(repository.findUser(DEVELOPER)).thenReturn(Optional.of(developerUser(false)));
        assertThat(assertThrows(OpsException.class, () -> service.session(DEVELOPER)).getError())
                .isEqualTo(OpsError.UNAUTHENTICATED);
    }

    @Test
    void failedLoginHasNoAccessAndRecordsOnlyAccountTarget() {
        when(repository.findUserByUsername("dev")).thenReturn(Optional.of(developerUser(true)));
        when(passwordHasher.matches(PASSWORD, HASH)).thenReturn(false);
        assertThat(assertThrows(OpsException.class, () -> service.login("dev", PASSWORD)).getError())
                .isEqualTo(OpsError.UNAUTHENTICATED);
        verify(repository).appendAudit(DEVELOPER, "LOGIN", "dev", "FAILED");
        verify(repository, never()).permissions(anyLong());
    }

    @Test
    void skipsBootstrapAfterAnEnabledAdministratorExists() {
        when(repository.countEnabledSuperAdmins()).thenReturn(1L);
        service.bootstrap("bootstrap", PASSWORD);
        verify(repository).lockAdministration();
        verify(repository, never()).insertUser(anyString(), anyString(), anyString());
    }

    @Test
    void capsPaginationAndRejectsUnrepresentableBcryptPasswords() {
        assertThat(assertThrows(OpsException.class, () -> service.listUsers(0, 101)).getError())
                .isEqualTo(OpsError.INVALID_PARAMETER);
        assertThat(assertThrows(OpsException.class, () -> service.resetPassword(ADMIN, DEVELOPER, "团".repeat(25)))
                .getError()).isEqualTo(OpsError.INVALID_PARAMETER);
        verify(repository, never()).updatePassword(anyLong(), anyString());
    }

    @Test
    void rejectsPasswordShorterThanSixCharacters() {
        assertThat(assertThrows(OpsException.class, () -> service.resetPassword(ADMIN, DEVELOPER, "Ab123"))
                .getError()).isEqualTo(OpsError.INVALID_PARAMETER);
        verify(repository, never()).updatePassword(anyLong(), anyString());
    }

    private OpsUser adminUser(boolean enabled) {
        return new OpsUser(ADMIN, "admin", "管理员", HASH, enabled, 3, Set.of(RoleCode.SUPER_ADMIN));
    }

    private OpsUser developerUser(boolean enabled) {
        return new OpsUser(DEVELOPER, "dev", "开发者", HASH, enabled, 5, Set.of(RoleCode.DEVELOPER));
    }

    private void grant(long id, String... codes) {
        when(repository.permissions(id)).thenReturn(java.util.Arrays.stream(codes)
                .map(code -> new PermissionGrant(code, null, code, PermissionKind.ACTION, 0)).toList());
    }
}
