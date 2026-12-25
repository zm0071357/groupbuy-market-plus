package groupbuy.ops.infrastructure;

import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO;
import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.domain.account.ops.adapter.port.IOpsPasswordHashPort;
import groupbuy.ops.domain.account.ops.adapter.repository.ISystemRepository;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.service.impl.SystemManagementService;
import groupbuy.ops.infrastructure.adapter.repository.PlatformLoginRepository;
import groupbuy.ops.infrastructure.adapter.repository.SystemRepository;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
import groupbuy.ops.infrastructure.dao.IPlatformLoginDao;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 加载应用的真实 Mapper XML 并验证系统管理的数据库契约。 */
class SystemPersistenceTest {

    private ISystemRepository repository;
    private PlatformLoginRepository loginIdentities;
    private TransactionTemplate transaction;
    private SystemManagementService service;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/2026-12-04-1-ops-system.sql"),
                new ClassPathResource("db/migration/2026-12-09-1-platform-login-identity.sql"))
                .execute(dataSource);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/ops_system_mapper.xml"),
                new ClassPathResource("mybatis/mapper/platform_login_mapper.xml"));
        var systemRepository = new SystemRepository();
        var session = new SqlSessionTemplate(factory.getObject());
        var platformLoginDao = session.getMapper(IPlatformLoginDao.class);
        loginIdentities = new PlatformLoginRepository();
        ReflectionTestUtils.setField(loginIdentities, "dao", platformLoginDao);
        ReflectionTestUtils.setField(systemRepository, "dao", session.getMapper(IOpsSystemDao.class));
        ReflectionTestUtils.setField(systemRepository, "platformLoginDao", platformLoginDao);
        var transactionManager = new DataSourceTransactionManager(dataSource);
        transaction = new TransactionTemplate(transactionManager);
        var proxyFactory = new ProxyFactory(systemRepository);
        proxyFactory.addAdvice(new TransactionInterceptor(transactionManager, new AnnotationTransactionAttributeSource()));
        repository = (ISystemRepository) proxyFactory.getProxy();
        service = new SystemManagementService();
        ReflectionTestUtils.setField(service, "repository", repository);
        ReflectionTestUtils.setField(service, "passwordHasher", new IOpsPasswordHashPort() {
            @Override
            public String encode(String password) {
                return "test-hash";
            }

            @Override
            public boolean matches(String password, String hash) {
                return false;
            }
        });
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void changesVersionForPasswordAndStatusButNotForRoles() {
        long userId = repository.withAdministrationLock(() -> repository.createAccount(
                0L, "CREATE_USER", "version-test", "会话测试", "old-hash", Set.of(RoleCodeEnum.DEVELOPER)).id());
        var original = repository.findUserByUsername("version-test").orElseThrow();
        assertEquals(userId, original.id());

        repository.withAdministrationLock(() -> {
            repository.changeRoles(0L, userId, Set.of(RoleCodeEnum.OPERATOR));
            return null;
        });
        var roleChanged = repository.findUser(userId).orElseThrow();
        assertEquals(Set.of(RoleCodeEnum.OPERATOR), roleChanged.roles());
        assertEquals(original.authVersion(), roleChanged.authVersion());

        var passwordChange = roleChanged.withPasswordHash("new-hash");
        transaction.executeWithoutResult(status ->
                repository.changePassword(0L, passwordChange, roleChanged.authVersion()));
        var passwordChanged = repository.findUser(userId).orElseThrow();
        assertEquals("new-hash", passwordChanged.passwordHash());
        assertEquals(original.authVersion() + 1, passwordChanged.authVersion());

        // 旧快照不能覆盖另一次操作已经推进的会话版本。
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status ->
                repository.changeEnabled(0L, roleChanged.withEnabled(false), roleChanged.authVersion())));
        var afterRejectedWrite = repository.findUser(userId).orElseThrow();
        assertTrue(afterRejectedWrite.enabled());
        assertEquals(passwordChanged.passwordHash(), afterRejectedWrite.passwordHash());
        assertEquals(passwordChanged.authVersion(), afterRejectedWrite.authVersion());

        transaction.executeWithoutResult(status ->
                repository.changeEnabled(0L, passwordChanged.withEnabled(false), passwordChanged.authVersion()));
        var disabled = repository.findUser(userId).orElseThrow();
        assertFalse(disabled.enabled());
        assertEquals(original.authVersion() + 2, disabled.authVersion());
    }

    @Test
    void readsOnlyStoredRoleBindingsAndKeepsThePermissionCatalogSeparate() {
        bindRole("DEVELOPER", "system:user:list");
        bindRole("OPERATOR", "system:user:list");
        bindRole("OPERATOR", "system:user:create");

        assertEquals(List.of(), repository.permissionsForRoles(Set.of(RoleCodeEnum.SUPER_ADMIN)));
        assertEquals(List.of(), repository.permissionsForRoles(Set.of()));
        assertEquals(List.of("system:user:list", "system:user:create"),
                repository.permissionsForRoles(Set.of(RoleCodeEnum.DEVELOPER, RoleCodeEnum.OPERATOR))
                        .stream().map(PermissionGrantVO::code).toList());
        assertEquals("system", repository.permissionCatalog().get(0).code());
    }

    @Test
    void createsOperatorTogetherWithPlatformLoginAndAudit() {
        var account = repository.withAdministrationLock(() -> repository.createAccount(
                0L, "CREATE_USER", "local-operator", "本地账号", "hash", Set.of(RoleCodeEnum.OPERATOR)));

        assertEquals("local-operator", repository.findUser(account.id()).orElseThrow().username());
        assertEquals(account.id(), loginIdentities.findByUsername("local-operator").orElseThrow().accountId());
        assertTrue(repository.listAudits(0L, 10).stream()
                .anyMatch(audit -> "CREATE_USER".equals(audit.action()) && Long.toString(account.id()).equals(audit.target())));
    }

    @Test
    void mapsPlatformLoginTypeUsernameAndOptionalVerifiedEmail() {
        assertTrue(loginIdentities.reserveUsername(AccountTypeEnum.MERCHANT, 27L, "00000027"));
        assertEquals(new PlatformLoginIdentityVO(AccountTypeEnum.MERCHANT, 27L, "00000027", null),
                loginIdentities.findByUsername("00000027").orElseThrow());

        assertTrue(loginIdentities.verifyMerchantEmail(27L, "merchant@example.test"));
        var expected = new PlatformLoginIdentityVO(AccountTypeEnum.MERCHANT, 27L, "00000027", "merchant@example.test");
        assertEquals(expected, loginIdentities.findByAccount(AccountTypeEnum.MERCHANT, 27L).orElseThrow());
        assertEquals(expected, loginIdentities.findByEmail("merchant@example.test").orElseThrow());
    }

    @Test
    void accountCreationRollsBackWhenTheSharedLoginNameIsTaken() {
        var admin = service.bootstrap("initial-admin", "admin-test-password").orElseThrow();
        assertEquals(AccountTypeEnum.OPERATOR, loginIdentities.findByUsername(admin.username()).orElseThrow().accountType());
        assertTrue(loginIdentities.reserveUsername(AccountTypeEnum.MERCHANT, 27L, "shared-name"));
        var actor = service.session(admin.id(), repository.findUser(admin.id()).orElseThrow().authVersion());

        var failure = assertThrows(OpsException.class,
                () -> service.createUser(actor, "shared-name", "登录名重复", "operator-test-password", Set.of(RoleCodeEnum.OPERATOR)));

        assertEquals(OpsErrorCodeEnum.CONFLICT, failure.getError());
        assertTrue(repository.findUserByUsername("shared-name").isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM ops_audit_log WHERE action = 'CREATE_USER'", Integer.class));
    }

    private void bindRole(String role, String permission) {
        jdbc.update("INSERT INTO ops_role_permission (role_code, permission_code) VALUES (?, ?)", role, permission);
    }
}
