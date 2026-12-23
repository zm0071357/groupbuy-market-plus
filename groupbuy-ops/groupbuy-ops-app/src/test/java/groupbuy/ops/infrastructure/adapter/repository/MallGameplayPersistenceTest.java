package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.infrastructure.dao.MallGameplayDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MallGameplayPersistenceTest {
    private static final String MALL_ID = "mall-a";
    private MallGameplayRepositoryAdapter repository;
    private TransactionTemplate transaction;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepare() throws Exception {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE ops_mall_activity_policy (
                    mall_id VARCHAR(32) PRIMARY KEY,
                    play_mask TINYINT NOT NULL DEFAULT 7,
                    discount_mask TINYINT NOT NULL DEFAULT 31
                )
                """);
        jdbc.execute("""
                CREATE TABLE ops_mall_skip_group_rule (
                    mall_id VARCHAR(32) PRIMARY KEY,
                    enabled BOOLEAN NOT NULL DEFAULT FALSE
                )
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_gameplay_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallGameplayDao.class);
        repository = new MallGameplayRepositoryAdapter(dao);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void defaultsPermitAllRegularPlaysAndDiscounts() {
        var defaults = repository.effective(MALL_ID);
        assertEquals(List.of("ORDINARY", "LADDER", "OLD_BRINGS_NEW"), defaults.playTypes());
        assertEquals(List.of("ZJ", "MJ", "ZK", "MZK", "N"), defaults.discountStrategies());
        assertEquals(defaults, transaction.execute(status -> repository.withCurrent(MALL_ID, policy -> policy)));
    }

    @Test
    void activityWritesFollowOnlyTheMallSelections() {
        transaction.executeWithoutResult(status -> repository.withMallPolicyLock(MALL_ID, () -> {
            jdbc.update("UPDATE ops_mall_activity_policy SET play_mask = 6, discount_mask = 4 WHERE mall_id = ?", MALL_ID);
            jdbc.update("INSERT INTO ops_mall_skip_group_rule (mall_id, enabled) VALUES (?, TRUE)", MALL_ID);
            return null;
        }));

        var effective = repository.effective(MALL_ID);
        assertEquals(List.of("LADDER", "OLD_BRINGS_NEW", "SKIP_GROUP"), effective.playTypes());
        assertEquals(List.of("ZK"), effective.discountStrategies());
        assertEquals(effective, transaction.execute(status -> repository.withCurrent(MALL_ID, policy -> policy)));
        assertFalse(repository.effective("mall-b").allows("SKIP_GROUP"));
        assertTrue(repository.effective("mall-b").allowsDiscount("ZJ"));
    }
}
