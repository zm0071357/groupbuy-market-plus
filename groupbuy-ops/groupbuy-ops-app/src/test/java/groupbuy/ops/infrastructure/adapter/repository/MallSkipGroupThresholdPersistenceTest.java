package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.model.valobj.MallSkipGroupThresholdVO;
import groupbuy.ops.infrastructure.dao.MallSkipGroupThresholdDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MallSkipGroupThresholdPersistenceTest {

    @Test
    void insertsAndUpdatesSettingsInEachMallWithoutCrossingMallBoundaries() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE ops_mall_skip_group_rule (
                    mall_id VARCHAR(32) PRIMARY KEY,
                    enabled BOOLEAN NOT NULL DEFAULT FALSE,
                    required_orders INT NOT NULL
                )
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_skip_group_threshold_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallSkipGroupThresholdDao.class);
        var repository = new MallSkipGroupThresholdStore(dao);

        assertTrue(repository.find("mall-a").isEmpty());
        var minimum = new MallSkipGroupThresholdVO(true, 1);
        var extended = new MallSkipGroupThresholdVO(false, 14);
        repository.save("mall-a", minimum);
        repository.save("mall-b", extended);
        assertEquals(minimum, repository.find("mall-a").orElseThrow());
        assertEquals(extended, repository.find("mall-b").orElseThrow());

        var changed = new MallSkipGroupThresholdVO(false, 9);
        repository.save("mall-a", changed);
        assertEquals(changed, repository.find("mall-a").orElseThrow());
        assertEquals(extended, repository.find("mall-b").orElseThrow());
        assertEquals(2L, jdbc.queryForObject("SELECT COUNT(*) FROM ops_mall_skip_group_rule", Long.class));
    }
}
