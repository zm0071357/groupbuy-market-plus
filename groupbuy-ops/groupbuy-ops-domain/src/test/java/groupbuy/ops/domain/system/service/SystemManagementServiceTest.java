package groupbuy.ops.domain.system.service;

import groupbuy.ops.domain.system.model.entity.OpsUserEntity;
import groupbuy.ops.domain.system.adapter.port.IOpsPasswordHashPort;
import groupbuy.ops.domain.system.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.system.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.system.adapter.repository.ISystemRepository;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.system.service.impl.SystemManagementService;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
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

    private final ISystemRepository repository = mock(ISystemRepository.class);
    private final IOpsPasswordHashPort passwordHasher = mock(IOpsPasswordHashPort.class);
    private AnnotationConfigApplicationContext context;
    private SystemManagementService service;

    @BeforeEach
    void prepare() {
        when(passwordHasher.encode(anyString())).thenReturn("dummy-hash");
        context = new AnnotationConfigApplicationContext();
        context.registerBean("repository", ISystemRepository.class, () -> repository);
        context.registerBean("passwordHasher", IOpsPasswordHashPort.class, () -> passwordHasher);
        context.register(SystemManagementService.class);
        context.refresh();
        service = context.getBean(SystemManagementService.class);
        when(repository.findUser(ADMIN)).thenReturn(Optional.of(adminUser(true)));
        when(repository.findUser(DEVELOPER)).thenReturn(Optional.of(developerUser(true)));
        when(repository.withAdministrationLock(any())).thenAnswer(invocation ->
                invocation.<Supplier<?>>getArgument(0).get());
    }

    @AfterEach
    void closeContext() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void unknownAccountUsesDigestInitializedAfterInjection() {
        assertThat(assertThrows(OpsException.class, () -> service.login("unknown-user", PASSWORD)).getError())
                .isEqualTo(OpsErrorCodeEnum.UNAUTHENTICATED);
        verify(passwordHasher).matches(PASSWORD, "dummy-hash");
    }

    @Test
    void superAdminUsesPermissionCatalogInsteadOfRoleBindings() {
        when(repository.permissionCatalog()).thenReturn(List.of(
                new PermissionGrantVO("system:user:list", null, "查询用户", PermissionKindEnum.ACTION, 1)));

        assertThat(service.session(ADMIN, 3).permissions())
                .extracting(PermissionGrantVO::code).containsExactly("system:user:list");
        verify(repository, never()).permissionsForRoles(any());
    }

    @Test
    void cannotDisableOrDemoteTheLastEnabledAdministrator() {
        when(repository.countEnabledSuperAdmins()).thenReturn(1L);
        grant(ADMIN, "system:user:enable", "system:user:assign-role");

        assertThat(assertThrows(OpsException.class, () -> service.setEnabled(actor(ADMIN), ADMIN, false)).getError())
                .isEqualTo(OpsErrorCodeEnum.CONFLICT);
        assertThat(assertThrows(OpsException.class,
                () -> service.assignRoles(actor(ADMIN, "system:user:assign-role"), ADMIN, Set.of(RoleCodeEnum.OPERATOR))).getError())
                .isEqualTo(OpsErrorCodeEnum.CONFLICT);
        verify(repository, never()).updateEnabled(any(), anyLong());
        verify(repository, never()).replaceRoles(ADMIN, Set.of(RoleCodeEnum.OPERATOR));
    }

    @Test
    void rechecksPermissionWhileHoldingTheAdministrationGuard() {
        when(repository.permissionsForRoles(Set.of(RoleCodeEnum.DEVELOPER))).thenReturn(List.of());
        assertThat(assertThrows(OpsException.class,
                () -> service.setEnabled(actor(DEVELOPER), ADMIN, false)).getError()).isEqualTo(OpsErrorCodeEnum.FORBIDDEN);
        InOrder order = inOrder(repository);
        order.verify(repository).withAdministrationLock(any());
        order.verify(repository).permissionsForRoles(Set.of(RoleCodeEnum.DEVELOPER));
        verify(repository, never()).updateEnabled(any(), anyLong());
    }

    @Test
    void rejectsConcurrentSessionRevocationWhileHoldingTheAdministrationLock() {
        var expiredActor = new SessionIdentityVO(ADMIN, "admin", "管理员", 2, Set.of(RoleCodeEnum.SUPER_ADMIN), List.of());

        assertThat(assertThrows(OpsException.class, () -> service.setEnabled(expiredActor, DEVELOPER, false)).getError())
                .isEqualTo(OpsErrorCodeEnum.UNAUTHENTICATED);
        InOrder order = inOrder(repository);
        order.verify(repository).withAdministrationLock(any());
        order.verify(repository).findUser(ADMIN);
        verify(repository, never()).updateEnabled(any(), anyLong());
    }

    @Test
    void accountStatusAndPasswordChangesSupplyTheNextVersionAndWriteCondition() {
        grant(ADMIN, "system:user:enable", "system:user:reset-password");
        when(passwordHasher.encode(PASSWORD)).thenReturn("updated-hash");
        var current = developerUser(true);

        service.setEnabled(actor(ADMIN), DEVELOPER, false);
        verify(repository).updateEnabled(argThat(user -> user.id() == DEVELOPER
                && !user.enabled() && user.authVersion() == 6L), eq(5L));
        service.resetPassword(actor(ADMIN, "system:user:reset-password"), DEVELOPER, PASSWORD);
        verify(repository).updatePassword(argThat(user -> user.id() == DEVELOPER
                && "updated-hash".equals(user.passwordHash()) && user.authVersion() == 6L), eq(5L));
        assertThat(current.withEnabled(false).authVersion()).isEqualTo(6L);
        assertThat(current.withPasswordHash("updated-hash").authVersion()).isEqualTo(6L);
        assertThat(current.withEnabled(true)).isSameAs(current);
    }

    @Test
    void createsOperatorWithPasswordHashAndAuditsTheActingUser() {
        String minimumPassword = "Abc123";
        grant(ADMIN, "system:user:create", "system:user:assign-role");
        when(repository.findUserByUsername("new-operator")).thenReturn(Optional.empty());
        when(passwordHasher.encode(minimumPassword)).thenReturn(HASH);
        when(repository.insertUser("new-operator", "新运营", HASH)).thenReturn(3L);
        when(repository.reserveLoginName(3L, "new-operator")).thenReturn(true);
        when(repository.findUser(3L)).thenReturn(Optional.of(new OpsUserEntity(3L, "new-operator", "新运营",
                HASH, true, 1, Set.of(RoleCodeEnum.OPERATOR))));

        var creator = actor(ADMIN, "system:user:create", "system:user:assign-role");
        assertThat(service.createUser(creator, "new-operator", "新运营", minimumPassword, Set.of(RoleCodeEnum.OPERATOR)).roles())
                .containsExactly(RoleCodeEnum.OPERATOR);
        InOrder order = inOrder(repository);
        order.verify(repository).insertUser("new-operator", "新运营", HASH);
        order.verify(repository).replaceRoles(3L, Set.of(RoleCodeEnum.OPERATOR));
        order.verify(repository).reserveLoginName(3L, "new-operator");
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
        assertThat(identity.permissions()).extracting(PermissionGrantVO::code).containsExactly("config:list");
        verify(repository, never()).appendAudit(DEVELOPER, "LOGIN", "dev", "SUCCESS");
        service.recordLoginSuccess(identity);
        verify(repository).appendAudit(DEVELOPER, "LOGIN", "dev", "SUCCESS");

        when(repository.findUser(DEVELOPER)).thenReturn(Optional.of(developerUser(false)));
        assertThat(assertThrows(OpsException.class, () -> service.session(DEVELOPER, 5)).getError())
                .isEqualTo(OpsErrorCodeEnum.UNAUTHENTICATED);
    }

    @Test
    void rejectsOldSessionVersionEvenWhenTheAccountIsEnabled() {
        assertThat(assertThrows(OpsException.class, () -> service.session(DEVELOPER, 4)).getError())
                .isEqualTo(OpsErrorCodeEnum.UNAUTHENTICATED);
        verify(repository, never()).permissionsForRoles(any());
    }

    @Test
    void sessionWithCurrentVersionQueriesCurrentPermissions() {
        grant(DEVELOPER, "config:list");
        assertThat(service.session(DEVELOPER, 5).permissions())
                .extracting(PermissionGrantVO::code).containsExactly("config:list");
        grant(DEVELOPER, "other:list");
        assertThat(service.session(DEVELOPER, 5).permissions())
                .extracting(PermissionGrantVO::code).containsExactly("other:list");
    }

    @Test
    void failedLoginHasNoAccessAndRecordsOnlyAccountTarget() {
        when(repository.findUserByUsername("dev")).thenReturn(Optional.of(developerUser(true)));
        when(passwordHasher.matches(PASSWORD, HASH)).thenReturn(false);
        assertThat(assertThrows(OpsException.class, () -> service.login("dev", PASSWORD)).getError())
                .isEqualTo(OpsErrorCodeEnum.UNAUTHENTICATED);
        verify(repository).appendAudit(DEVELOPER, "LOGIN", "dev", "FAILED");
        verify(repository, never()).permissionsForRoles(any());
    }

    @Test
    void skipsBootstrapAfterAnEnabledAdministratorExists() {
        when(repository.countEnabledSuperAdmins()).thenReturn(1L);
        service.bootstrap("bootstrap", PASSWORD);
        verify(repository).withAdministrationLock(any());
        verify(repository, never()).insertUser(anyString(), anyString(), anyString());
    }

    @Test
    void capsPaginationAndRejectsUnrepresentableBcryptPasswords() {
        grant(ADMIN, "system:user:list");
        assertThat(assertThrows(OpsException.class, () -> service.listUsers(actor(ADMIN), 0, 101)).getError())
                .isEqualTo(OpsErrorCodeEnum.INVALID_PARAMETER);
        var resetter = actor(ADMIN, "system:user:reset-password");
        assertThat(assertThrows(OpsException.class, () -> service.resetPassword(resetter, DEVELOPER, "团".repeat(25)))
                .getError()).isEqualTo(OpsErrorCodeEnum.INVALID_PARAMETER);
        verify(repository, never()).updatePassword(any(), anyLong());
    }

    @Test
    void rejectsPasswordShorterThanSixCharacters() {
        var resetter = actor(ADMIN, "system:user:reset-password");
        assertThat(assertThrows(OpsException.class, () -> service.resetPassword(resetter, DEVELOPER, "Ab123"))
                .getError()).isEqualTo(OpsErrorCodeEnum.INVALID_PARAMETER);
        verify(repository, never()).updatePassword(any(), anyLong());
    }

    @Test
    void systemReadOperationsRejectPermissionsRevokedAfterIdentityWasLoaded() {
        var actor = actor(DEVELOPER, "system:user:list", "system:role:list", "system:audit:list");
        grant(DEVELOPER);

        assertThat(assertThrows(OpsException.class, () -> service.listUsers(actor, 0, 20)).getError())
                .isEqualTo(OpsErrorCodeEnum.FORBIDDEN);
        assertThat(assertThrows(OpsException.class, () -> service.listRoles(actor)).getError())
                .isEqualTo(OpsErrorCodeEnum.FORBIDDEN);
        assertThat(assertThrows(OpsException.class, () -> service.listAudits(actor, 0, 20)).getError())
                .isEqualTo(OpsErrorCodeEnum.FORBIDDEN);
        verify(repository, never()).listUsers(0, 20);
        verify(repository, never()).listAudits(0, 20);
    }

    @Test
    void accountIdentityIsIndependentOfPasswordAndEnabledState() {
        var current = developerUser(true);
        var disabled = current.withEnabled(false);
        var reset = current.withPasswordHash("another-hash");

        assertThat(disabled).isEqualTo(current).hasSameHashCodeAs(current);
        assertThat(reset).isEqualTo(current).hasSameHashCodeAs(current);
        assertThat(adminUser(true)).isNotEqualTo(current);
    }

    @Test
    void builderKeepsRolesImmutableAndHidesPasswordHashInLogs() {
        var sourceRoles = EnumSet.of(RoleCodeEnum.DEVELOPER);
        var builder = OpsUserEntity.builder()
                .id(DEVELOPER)
                .username("dev")
                .displayName("开发者")
                .passwordHash("sensitive-test-hash")
                .enabled(true)
                .authVersion(5)
                .roles(sourceRoles);
        var account = builder.build();

        sourceRoles.add(RoleCodeEnum.SUPER_ADMIN);
        assertThat(account.roles()).containsExactly(RoleCodeEnum.DEVELOPER);
        assertThat(account.enabled()).isTrue();
        assertThat(account.toString()).doesNotContain("sensitive-test-hash");
        assertThat(builder.toString()).doesNotContain("sensitive-test-hash");
    }

    private OpsUserEntity adminUser(boolean enabled) {
        return new OpsUserEntity(ADMIN, "admin", "管理员", HASH, enabled, 3, Set.of(RoleCodeEnum.SUPER_ADMIN));
    }

    private OpsUserEntity developerUser(boolean enabled) {
        return new OpsUserEntity(DEVELOPER, "dev", "开发者", HASH, enabled, 5, Set.of(RoleCodeEnum.DEVELOPER));
    }

    private void grant(long id, String... codes) {
        var grants = java.util.Arrays.stream(codes)
                .map(code -> new PermissionGrantVO(code, null, code, PermissionKindEnum.ACTION, 0)).toList();
        if (id == ADMIN) {
            when(repository.permissionCatalog()).thenReturn(grants);
        } else {
            when(repository.permissionsForRoles(Set.of(RoleCodeEnum.DEVELOPER))).thenReturn(grants);
        }
    }

    private SessionIdentityVO actor(long id, String... codes) {
        var user = id == ADMIN ? adminUser(true) : developerUser(true);
        var grants = java.util.Arrays.stream(codes)
                .map(code -> new PermissionGrantVO(code, null, code, PermissionKindEnum.ACTION, 0)).toList();
        return new SessionIdentityVO(user.id(), user.username(), user.displayName(), user.authVersion(),
                user.roles(), grants);
    }
}
