package groupbuy.ops.infrastructure;

import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentityVO;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.domain.system.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;
import groupbuy.ops.infrastructure.adapter.repository.PlatformLoginRepository;
import groupbuy.ops.infrastructure.adapter.repository.SystemRepository;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
import groupbuy.ops.infrastructure.dao.IPlatformLoginDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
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

    private SystemRepository repository;
    private PlatformLoginRepository loginIdentities;
    private TransactionTemplate transaction;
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
        repository = new SystemRepository();
        var session = new SqlSessionTemplate(factory.getObject());
        loginIdentities = new PlatformLoginRepository();
        ReflectionTestUtils.setField(loginIdentities, "dao", session.getMapper(IPlatformLoginDao.class));
        ReflectionTestUtils.setField(repository, "dao", session.getMapper(IOpsSystemDao.class));
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void changesVersionForPasswordAndStatusButNotForRoles() {
        long userId = transaction.execute(status -> {
            repository.lockAdministration();
            long id = repository.insertUser("version-test", "会话测试", "old-hash");
            repository.replaceRoles(id, Set.of(RoleCodeEnum.DEVELOPER));
            return id;
        });
        var original = repository.findUserByUsername("version-test").orElseThrow();
        assertEquals(userId, original.id());

        transaction.executeWithoutResult(status -> {
            repository.lockAdministration();
            repository.replaceRoles(userId, Set.of(RoleCodeEnum.OPERATOR));
        });
        var roleChanged = repository.findUser(userId).orElseThrow();
        assertEquals(Set.of(RoleCodeEnum.OPERATOR), roleChanged.roles());
        assertEquals(original.authVersion(), roleChanged.authVersion());

        var passwordChange = roleChanged.withPasswordHash("new-hash");
        transaction.executeWithoutResult(status ->
                repository.updatePassword(passwordChange, roleChanged.authVersion()));
        var passwordChanged = repository.findUser(userId).orElseThrow();
        assertEquals("new-hash", passwordChanged.passwordHash());
        assertEquals(original.authVersion() + 1, passwordChanged.authVersion());

        // 旧快照不能覆盖另一次操作已经推进的会话版本。
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status ->
                repository.updateEnabled(roleChanged.withEnabled(false), roleChanged.authVersion())));
        assertEquals(passwordChanged, repository.findUser(userId).orElseThrow());

        transaction.executeWithoutResult(status ->
                repository.updateEnabled(passwordChanged.withEnabled(false), passwordChanged.authVersion()));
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
    void insertingOperatorLeavesPlatformLoginRegistrationToUseCase() {
        long userId = transaction.execute(status -> repository.insertUser("local-operator", "本地账号", "hash"));

        assertEquals("local-operator", repository.findUser(userId).orElseThrow().username());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM platform_login_identity WHERE username = ?",
                Integer.class, "local-operator"));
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

    private void bindRole(String role, String permission) {
        jdbc.update("INSERT INTO ops_role_permission (role_code, permission_code) VALUES (?, ?)", role, permission);
    }
}
