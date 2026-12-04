package groupbuy.ops.infrastructure.system;

import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.RoleCode;
import groupbuy.ops.infrastructure.system.dao.OpsSystemDao;
import groupbuy.ops.infrastructure.system.repository.MyBatisSystemRepository;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 使用独立 H2 数据库校验迁移、Mapper 绑定和权限查询。 */
class OpsSystemRepositoryTest {

    private MyBatisSystemRepository repository;
    private TransactionTemplate transaction;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/2026-12-04-1-ops-system.sql"))
                .execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        var factory = factoryBean.getObject();
        factory.getConfiguration().addMapper(OpsSystemDao.class);
        var mapper = new SqlSessionTemplate(factory).getMapper(OpsSystemDao.class);
        repository = new MyBatisSystemRepository(mapper);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void superAdminSeesNewPermissionsAndDisabledUsersSeeNone() {
        long admin = create("admin", Set.of(RoleCode.SUPER_ADMIN));
        long developer = create("developer", Set.of(RoleCode.DEVELOPER));
        assertEquals(List.of("system", "system:user", "system:role", "system:audit"),
                repository.permissions(admin).stream()
                        .filter(grant -> !grant.kind().name().equals("ACTION"))
                        .map(PermissionGrant::code).toList());
        assertEquals(List.of(), repository.permissions(developer));

        jdbc.update("insert into ops_permission (code, parent_code, label, permission_kind, sort_order)"
                + " values (?, ?, ?, ?, ?)", "system:user:view-extra", "system:user", "用户详情", "ACTION", 100);
        assertTrue(repository.permissions(admin).stream()
                .anyMatch(grant -> "system:user:view-extra".equals(grant.code())));

        transaction.executeWithoutResult(status -> {
            repository.lockAdministration();
            repository.updateEnabled(admin, false);
        });
        assertEquals(List.of(), repository.permissions(admin));
        assertEquals(0, repository.countEnabledSuperAdmins());
    }

    @Test
    void parameterMigrationGrantsSharedPermissionsAndKeepsSensitiveWritesForSuperAdmin() {
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/2026-12-04-2-ops-parameter-config.sql"))
                .execute(java.util.Objects.requireNonNull(jdbc.getDataSource()));
        long admin = create("parameter-admin", Set.of(RoleCode.SUPER_ADMIN));
        long developer = create("parameter-developer", Set.of(RoleCode.DEVELOPER));
        long operator = create("parameter-operator", Set.of(RoleCode.OPERATOR));

        var shared = Set.of("config", "config:mall", "config:mall:list", "config:mall:update", "config:dcc", "config:dcc:list");
        for (long user : List.of(developer, operator)) {
            assertEquals(shared, Set.copyOf(repository.permissions(user).stream().map(PermissionGrant::code).toList()));
        }

        var adminCodes = repository.permissions(admin).stream().map(PermissionGrant::code).toList();
        assertTrue(adminCodes.containsAll(shared));
        assertTrue(adminCodes.containsAll(Set.of(
                "config:mall:register", "config:mall:enable", "config:mall:rotate-credential", "config:dcc:update")));
    }

    @Test
    void multipleRolesReturnDistinctGrantsAndAllAccountChangesBumpVersion() {
        long first = create("developer", Set.of(RoleCode.DEVELOPER));
        long second = create("operator", Set.of(RoleCode.OPERATOR));
        jdbc.update("insert into ops_role_permission (role_code, permission_code) values (?, ?)",
                "DEVELOPER", "system:user:list");
        jdbc.update("insert into ops_role_permission (role_code, permission_code) values (?, ?)",
                "OPERATOR", "system:user:list");

        assertThrows(IllegalStateException.class, repository::lockAdministration);
        long beforeVersion = repository.findUser(first).orElseThrow().authVersion();
        transaction.executeWithoutResult(status -> {
            repository.lockAdministration();
            repository.replaceRoles(first, Set.of(RoleCode.DEVELOPER, RoleCode.OPERATOR));
            repository.updatePassword(first, "synthetic-hash-v2");
            repository.updateEnabled(first, true);
        });
        assertEquals(beforeVersion + 3, repository.findUserByUsername("developer").orElseThrow().authVersion());
        assertEquals(Set.of(RoleCode.DEVELOPER, RoleCode.OPERATOR), repository.findUser(first).orElseThrow().roles());
        assertEquals(List.of("system:user:list"), repository.permissions(first).stream()
                .map(PermissionGrant::code).toList());
        assertEquals(List.of(second), repository.listUsers(first, 1).stream().map(user -> user.id()).toList());
    }

    @Test
    void failedAuthorizationTransactionRollsBackRoleLinksAndAudit() {
        long first = create("developer", Set.of(RoleCode.DEVELOPER));
        long beforeVersion = repository.findUser(first).orElseThrow().authVersion();
        transaction.executeWithoutResult(status -> {
            repository.lockAdministration();
            repository.replaceRoles(first, Set.of(RoleCode.SUPER_ADMIN));
            repository.appendAudit(0, "ASSIGN_ROLE", String.valueOf(first), "SUCCESS");
            status.setRollbackOnly();
        });
        assertEquals(Set.of(RoleCode.DEVELOPER), repository.findUser(first).orElseThrow().roles());
        assertEquals(beforeVersion, repository.findUser(first).orElseThrow().authVersion());
        assertEquals(List.of(), repository.listAudits(0, 10));

        repository.appendAudit(0, "LOGIN", "unknown", "FAILURE");
        var entry = repository.listAudits(0, 1).get(0);
        assertEquals(0, entry.actorId());
        assertEquals("FAILURE", entry.outcome());
        assertTrue(entry.createdAt().toEpochMilli() > 0);
    }

    @Test
    void anotherAdministratorWriteWaitsForTheSharedLockUntilCommit() throws Exception {
        long first = create("first-admin", Set.of(RoleCode.SUPER_ADMIN));
        create("second-admin", Set.of(RoleCode.SUPER_ADMIN));
        var workers = Executors.newFixedThreadPool(2);
        var firstUpdated = new CountDownLatch(1);
        var secondWaiting = new CountDownLatch(1);
        var allowCommit = new CountDownLatch(1);
        try {
            var firstWrite = workers.submit(() -> transaction.executeWithoutResult(status -> {
                repository.lockAdministration();
                repository.updateEnabled(first, false);
                firstUpdated.countDown();
                await(allowCommit);
            }));
            await(firstUpdated);
            var secondWrite = workers.submit(() -> transaction.execute(status -> {
                secondWaiting.countDown();
                repository.lockAdministration();
                return repository.countEnabledSuperAdmins();
            }));
            await(secondWaiting);
            assertThrows(TimeoutException.class, () -> secondWrite.get(150, TimeUnit.MILLISECONDS));
            allowCommit.countDown();
            firstWrite.get(5, TimeUnit.SECONDS);
            assertEquals(1L, secondWrite.get(5, TimeUnit.SECONDS));
        } finally {
            allowCommit.countDown();
            workers.shutdownNow();
        }
    }

    private long create(String username, Set<RoleCode> roles) {
        return transaction.execute(status -> {
            repository.lockAdministration();
            long id = repository.insertUser(username, username, "synthetic-hash");
            repository.replaceRoles(id, roles);
            return id;
        });
    }

    private void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS), "测试事务未按预期顺序执行");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("测试事务被中断", exception);
        }
    }
}
