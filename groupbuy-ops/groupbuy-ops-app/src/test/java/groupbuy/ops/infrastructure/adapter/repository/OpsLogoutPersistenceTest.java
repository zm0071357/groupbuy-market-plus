package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.ops.adapter.repository.IOpsLogoutRepository;
import groupbuy.ops.infrastructure.dao.IOpsLogoutTaskDao;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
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

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpsLogoutPersistenceTest {

    private static final String TOKEN = "ops-logout-persistence-test";
    private static final long ACTOR_ID = 42L;
    private static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");

    private IOpsLogoutRepository repository;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/2026-12-04-1-ops-system.sql"),
                new ClassPathResource("db/migration/2026-12-09-3-ops-logout-task.sql")).execute(dataSource);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/ops_system_mapper.xml"),
                new ClassPathResource("mybatis/mapper/ops_logout_task_mapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());

        var adapter = new OpsLogoutRepository();
        ReflectionTestUtils.setField(adapter, "dao", session.getMapper(IOpsLogoutTaskDao.class));
        ReflectionTestUtils.setField(adapter, "auditDao", session.getMapper(IOpsSystemDao.class));
        var cipher = new OpsLogoutTokenCipher();
        cipher.configure("MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=");
        ReflectionTestUtils.setField(adapter, "tokenCipher", cipher);
        var proxy = new ProxyFactory(adapter);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(dataSource),
                new AnnotationTransactionAttributeSource()));
        repository = (IOpsLogoutRepository) proxy.getProxy();
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void duplicatedAndConcurrentRecoveriesPersistOneAudit() throws Exception {
        String taskId = repository.enqueue(ACTOR_ID, TOKEN, NOW);
        assertEquals(taskId, repository.enqueue(ACTOR_ID, TOKEN, NOW));
        assertEquals(TOKEN, repository.findPending(taskId).orElseThrow().getToken());
        byte[] stored = jdbc.queryForObject("SELECT token_ciphertext FROM ops_logout_task WHERE task_id = ?",
                byte[].class, taskId);
        assertNotNull(stored);
        assertFalse(new String(stored, StandardCharsets.ISO_8859_1).contains(TOKEN));

        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> completeAfterRelease(taskId, start));
            var second = executor.submit(() -> completeAfterRelease(taskId, start));
            start.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM ops_audit_log WHERE action = 'LOGOUT'", Integer.class));
        assertTrue(repository.findPending(taskId).isEmpty());
        assertNull(jdbc.queryForObject("SELECT token_ciphertext FROM ops_logout_task WHERE task_id = ?", byte[].class, taskId));
        repository.deleteCompletedBefore(NOW.plus(1, ChronoUnit.DAYS), 1);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM ops_logout_task", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM ops_audit_log", Integer.class));
    }

    @Test
    void tamperedActorCannotUsePersistedToken() {
        String taskId = repository.enqueue(ACTOR_ID, TOKEN, NOW);
        jdbc.update("UPDATE ops_logout_task SET actor_id = ? WHERE task_id = ?", ACTOR_ID + 1, taskId);

        var failure = assertThrows(IllegalStateException.class, () -> repository.findPending(taskId));
        assertFalse(failure.toString().contains(TOKEN));
    }

    private Void completeAfterRelease(String taskId, CountDownLatch start) throws InterruptedException {
        assertTrue(start.await(5, TimeUnit.SECONDS));
        repository.complete(taskId, "LOGOUT", "SUCCESS", NOW);
        return null;
    }
}
