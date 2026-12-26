package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.domain.mall.adapter.repository.WebhookKeyRepository;
import groupbuy.market.plus.domain.mall.service.WebhookKeyService;
import groupbuy.market.plus.infrastructure.adapter.repository.WebhookKeyRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.WebhookKeyDao;
import groupbuy.market.plus.infrastructure.gateway.WebhookKeyCipher;
import groupbuy.market.plus.types.exception.AppException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Before;
import org.junit.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/** 隔离数据库执行实际 Mapper 与 Spring 事务，覆盖并发生成、轮换和回滚。 */
public class WebhookKeyPersistenceUnitTest {
    private WebhookKeyService service;
    private WebhookKeyRepository repository;
    private JdbcTemplate jdbc;

    @Before
    public void setup() throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(db);
        jdbc.execute("""
                create table group_buy_mall (
                  mall_id varchar(32) primary key, mall_scope varchar(8) not null,
                  webhook_revision int not null default 0, webhook_active_version int,
                  webhook_active varchar(128), webhook_pending varchar(128))
                """);
        jdbc.execute("""
                create table group_buy_webhook_key_audit (
                  mall_id varchar(32), revision int, account_id bigint, operation varchar(16),
                  create_time timestamp(3) default current_timestamp(3),
                  primary key (mall_id, revision))
                """);
        jdbc.update("insert into group_buy_mall(mall_id,mall_scope) values('a','EXTERNAL'),('b','INTERNAL')");
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(db);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/webhook_key_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(WebhookKeyDao.class);
        var cipher = new WebhookKeyCipher(Base64.getEncoder().encodeToString(new byte[32]), "");
        var proxy = new ProxyFactory(new WebhookKeyRepositoryImpl(dao, cipher));
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(db),
                new AnnotationTransactionAttributeSource()));
        repository = (WebhookKeyRepository) proxy.getProxy();
        service = new WebhookKeyService(repository);
    }

    @Test
    public void onlyOneWriterCanGenerateFromTheSameRevision() throws Exception {
        var start = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var first = workers.submit(() -> generate(start, 10L));
            var second = workers.submit(() -> generate(start, 11L));
            start.countDown();
            assertEquals(1, first.get(10, TimeUnit.SECONDS) + second.get(10, TimeUnit.SECONDS));
            assertEquals(1, service.status("a").revision());
            assertEquals(Integer.valueOf(1), jdbc.queryForObject("select count(*) from group_buy_webhook_key_audit", Integer.class));
        } finally {
            workers.shutdownNow();
        }
    }

    private int generate(CountDownLatch start, long actor) throws InterruptedException {
        start.await();
        try {
            service.generate("a", actor, 0);
            return 1;
        } catch (AppException failure) {
            assertEquals("E0061", failure.getCode());
            return 0;
        }
    }

    @Test
    public void oldVersionRemainsActiveUntilConfirmedAndStalePagesCannotActivate() {
        assertThrows(AppException.class, () -> service.generate("b", 7L, 0));
        var first = service.generate("a", 7L, 0);
        assertNull(repository.signingKey("a"));
        service.activate("a", 7L, first.version());
        byte[] original = Base64.getDecoder().decode(first.secret());
        assertArrayEquals(original, repository.signingKey("a"));
        var discarded = service.generate("a", 7L, 2);
        var next = service.generate("a", 8L, discarded.version());
        assertThrows(AppException.class, () -> service.activate("a", 7L, discarded.version()));
        assertArrayEquals(original, repository.signingKey("a"));
        service.activate("a", 8L, next.version());
        assertArrayEquals(Base64.getDecoder().decode(next.secret()), repository.signingKey("a"));
        assertFalse(service.status("a").pending());
        assertNotNull(service.status("a").changedAt());
        assertEquals(Integer.valueOf(next.version()), service.status("a").activeVersion());
        assertEquals(Long.valueOf(8), jdbc.queryForObject(
                "select account_id from group_buy_webhook_key_audit where mall_id='a' and revision=5 and operation='ACTIVATE'",
                Long.class));
    }

    @Test
    public void auditFailureRollsBackActivation() {
        service.generate("a", 7L, 0);
        jdbc.update("insert into group_buy_webhook_key_audit (mall_id,revision,account_id,operation) values ('a',2,7,'ACTIVATE')");
        assertThrows(DuplicateKeyException.class, () -> service.activate("a", 7L, 1));
        assertNull(repository.signingKey("a"));
        assertTrue(service.status("a").pending());
        assertEquals(1, service.status("a").revision());
    }
}
