package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.management.model.valobj.MallActivityPolicy;
import groupbuy.ops.infrastructure.dao.MallActivityPolicyDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MallActivityPolicyPersistenceTest {

    @Test
    void insertsAndUpdatesSettingsInEachMallWithoutCrossingMallBoundaries() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE ops_mall_activity_policy (
                    mall_id VARCHAR(32) PRIMARY KEY,
                    play_mask INT NOT NULL DEFAULT 7,
                    discount_mask INT NOT NULL DEFAULT 31
                )
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_activity_policy_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallActivityPolicyDao.class);
        var repository = new MallActivityPolicyStore(dao);

        assertTrue(repository.find("mall-a").isEmpty());
        var minimum = new MallActivityPolicy(1, 1);
        var extended = new MallActivityPolicy(7, 31);
        repository.save("mall-a", minimum);
        repository.save("mall-b", extended);
        assertEquals(minimum, repository.find("mall-a").orElseThrow());
        assertEquals(extended, repository.find("mall-b").orElseThrow());

        var changed = new MallActivityPolicy(0, 0);
        repository.save("mall-a", changed);
        assertEquals(changed, repository.find("mall-a").orElseThrow());
        assertEquals(extended, repository.find("mall-b").orElseThrow());
        assertEquals(2L, jdbc.queryForObject("SELECT COUNT(*) FROM ops_mall_activity_policy", Long.class));
    }
}
