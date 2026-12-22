package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.model.valobj.MallCustomerEligibilityRuleVO;
import groupbuy.ops.infrastructure.dao.MallCustomerEligibilityRuleDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MallCustomerEligibilityRulePersistenceTest {

    @Test
    void insertsAndUpdatesBothThresholdsInEachMallWithoutCrossingMallBoundaries() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE ops_mall_customer_rule (
                    mall_id VARCHAR(32) PRIMARY KEY,
                    new_customer_days INT NOT NULL,
                    max_completed_orders INT NOT NULL
                )
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_customer_eligibility_rule_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallCustomerEligibilityRuleDao.class);
        var repository = new MallCustomerEligibilityRuleStore(dao);

        assertTrue(repository.find("mall-a").isEmpty());
        var minimum = new MallCustomerEligibilityRuleVO(1, 0);
        var extended = new MallCustomerEligibilityRuleVO(14, 5);
        repository.save("mall-a", minimum);
        repository.save("mall-b", extended);
        assertEquals(minimum, repository.find("mall-a").orElseThrow());
        assertEquals(extended, repository.find("mall-b").orElseThrow());

        var changed = new MallCustomerEligibilityRuleVO(9, 2);
        repository.save("mall-a", changed);
        assertEquals(changed, repository.find("mall-a").orElseThrow());
        assertEquals(extended, repository.find("mall-b").orElseThrow());
        assertEquals(2L, jdbc.queryForObject("SELECT COUNT(*) FROM ops_mall_customer_rule", Long.class));
    }
}
