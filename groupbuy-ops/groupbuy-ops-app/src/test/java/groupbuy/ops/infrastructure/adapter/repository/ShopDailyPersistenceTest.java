package groupbuy.ops.infrastructure.adapter.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.infrastructure.dao.ShopDailyActivityDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class ShopDailyPersistenceTest {
    @Test
    void persistsFixedPricesAndAStablePublicationKeyAndScopesScheduleConflicts() throws Exception {
        var ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(ds);
        jdbc.execute("""
                CREATE TABLE ops_shop_daily_activity (id VARCHAR(36) PRIMARY KEY, mall_id VARCHAR(32),
                    merchant_id VARCHAR(128), external_shop_id VARCHAR(128), version BIGINT,
                    status VARCHAR(24), sku_id VARCHAR(32), goods_name VARCHAR(256), original_price DECIMAL(10,2),
                    spec_json VARCHAR(4000), start_at TIMESTAMP, end_at TIMESTAMP, publication_id VARCHAR(36),
                    activity_id VARCHAR(24), reason VARCHAR(256), next_attempt_at TIMESTAMP)
                """);
        jdbc.execute("""
                CREATE TABLE ops_shop_sso_association (mall_id VARCHAR(32), external_shop_id VARCHAR(128),
                    PRIMARY KEY (mall_id, external_shop_id))
                """);
        jdbc.update("INSERT INTO ops_shop_sso_association VALUES ('mall', 'shop1')");
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/shop_daily_activity_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(ShopDailyActivityDao.class);
        var repository = new ShopDailyRepositoryAdapter(dao, new ObjectMapper().findAndRegisterModules());
        assertEquals("shop1", dao.lockShop("mall", "shop1"));
        assertNull(dao.lockShop("other-mall", "shop1"));
        var start = Instant.parse("2027-01-01T10:00:00Z");
        var spec = new ShopDailyActivity.Spec("sku-1", "青禾拼团", "ORDINARY", start, start.plusSeconds(3600),
                60, 2, List.of(new ShopDailyActivity.Tier(3, new BigDecimal("79.00"), new BigDecimal("75.00"))), null);
        var draft = new ShopDailyActivity("id1", "mall", "shop1", "shop1", 1, DRAFT, spec,
                "双罐装", new BigDecimal("100.00"), null, null, null, null);
        repository.insert(draft);
        var scheduled = draft.schedule();
        assertTrue(repository.replace(draft, scheduled));
        assertFalse(repository.replace(draft, draft.schedule()));
        var saved = repository.find("mall", "shop1", "id1").orElseThrow();
        assertEquals(scheduled.publicationId(), saved.publicationId());
        assertTrue(repository.find("mall", "shop2", "id1").isEmpty());
        assertEquals(spec, saved.spec());
        assertEquals(List.of(saved), repository.due(start, 20));
        assertTrue(repository.overlaps(new ShopDailyActivity("id2", "mall", "shop1", "shop1", 1, SCHEDULED,
                spec, "双罐装", new BigDecimal("100.00"), "other", null, null, start)));
        assertFalse(repository.overlaps(new ShopDailyActivity("id3", "mall", "shop2", "shop2", 1, SCHEDULED,
                spec, "双罐装", new BigDecimal("100.00"), "other", null, null, start)));
    }
}
