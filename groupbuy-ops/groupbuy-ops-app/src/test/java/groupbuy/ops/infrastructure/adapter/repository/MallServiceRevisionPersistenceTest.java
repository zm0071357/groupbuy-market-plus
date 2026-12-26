package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.infrastructure.dao.IDeveloperMallDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** 老商城配置迁移和版本推进必须与配置变更一起提交或回滚。 */
class MallServiceRevisionPersistenceTest {
    @Test void compareAndAdvanceInOneTransaction() throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(db);
        jdbc.execute("create table ops_developer_mall (mall_id varchar(32) primary key)");
        jdbc.update("insert into ops_developer_mall values ('a'),('b')");
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/2026-12-26-1-sdk-service-config-revision.sql")).execute(db);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(db);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/developer_mall_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(IDeveloperMallDao.class);
        assertEquals(0L,dao.serviceConfigRevision("a"));
        assertEquals(1,dao.advanceServiceConfigRevision("a",0));
        assertEquals(0,dao.advanceServiceConfigRevision("a",0));
        new TransactionTemplate(new DataSourceTransactionManager(db)).executeWithoutResult(tx -> {
            assertEquals(1,dao.advanceServiceConfigRevision("a",1));
            tx.setRollbackOnly();
        });
        assertEquals(1L,dao.serviceConfigRevision("a"));
        assertEquals(0L,dao.serviceConfigRevision("b"));
    }
}
