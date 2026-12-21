package groupbuy.market.plus.test.unit.mapper;

import groupbuy.market.plus.infrastructure.dao.ActivityAdminDao;
import groupbuy.market.plus.infrastructure.dao.ActivityDao;
import groupbuy.market.plus.infrastructure.dao.po.SCSkuActivity;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;

import java.time.Instant;
import java.util.Map;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 验证发布路由保护及下架锁的 SQL 约束。 */
public class ActivityAdminMapperUnitTest {
    @Test
    public void merchantQueriesCarryBothOwnerKeysAndLookUpTheExternalProduct() throws Exception {
        Configuration cfg = MapperTestSupport.parse("mybatis/mapper/activity_admin_mapper.xml",
                "mybatis/mapper/sku_mapper.xml", "mybatis/mapper/activity_mapper.xml");
        String admin = ActivityAdminDao.class.getName() + ".";
        Map<String, Object> owner = Map.of("mallId", "mall-a", "merchantId", "shop-1");
        Map<String, Object> params = Map.of("owner", owner, "lock", true, "mapping", new SCSkuActivity());
        assertTrue(MapperTestSupport.sql(cfg, admin + "product", params).contains("external_goods_id = ?"));
        for (String method : List.of("products", "product", "list", "find", "updateDraft", "changeState",
                "findMappedActivity", "replaceInactiveMapping", "insertMapping", "stopManagedOpening")) {
            var boundSql = cfg.getMappedStatement(admin + method).getBoundSql(params);
            assertEquals(2, boundSql.getParameterMappings().stream()
                    .map(mapping -> mapping.getProperty())
                    .filter(property -> property.equals("owner.mallId") || property.equals("owner.merchantId"))
                    .count());
        }
    }

    @Test
    public void remapsClosedSalesWhileKeepingOpeningChecksSerialized() throws Exception {
        Configuration cfg = MapperTestSupport.parse("mybatis/mapper/activity_admin_mapper.xml",
                "mybatis/mapper/sku_mapper.xml", "mybatis/mapper/activity_mapper.xml");
        String admin = ActivityAdminDao.class.getName() + ".";
        String activity = ActivityDao.class.getName() + ".";
        Map<String, Object> legacyParams = Map.of("lock", true, "owner", Map.of("mallId", "", "merchantId", ""),
                "mapping", new SCSkuActivity());
        String product = MapperTestSupport.sql(cfg, admin + "product", legacyParams);
        assertTrue(product.endsWith("for update"));
        assertTrue(product.contains("mall_id = ? and merchant_id = ? and goods_id = ?"));
        String replace = MapperTestSupport.sql(cfg, admin + "replaceInactiveMapping", legacyParams);
        assertTrue(replace, replace.contains("a.opening_enabled = 0 or a.end_time <= now()"));
        assertFalse(replace, replace.contains("group_buy_team"));
        assertTrue(replace, replace.contains("m.campaign_original_price = ?"));
        assertTrue(MapperTestSupport.sql(cfg, activity + "getManagedOpeningForShare", 1L).endsWith("for share"));
        assertTrue(MapperTestSupport.sql(cfg, admin + "stopManagedOpening", legacyParams).contains("opening_enabled = 1"));
    }
    @Test
    public void sharedScheduleConflictQueryChecksOwnedSkuAndStrictlyOverlappingSaleWindows() throws Exception {
        var config = MapperTestSupport.parse("mybatis/mapper/activity_admin_mapper.xml",
                "mybatis/mapper/sku_mapper.xml");
        String statement = ActivityAdminDao.class.getName() + ".hasCampaignConflict";
        var params = Map.of("owner", Map.of("mallId", "mall-a", "merchantId", "shop-1"), "goodsId", "sku-a",
                "source", "open", "channel", "default", "startTime", Instant.parse("2026-12-21T09:00:00Z"),
                "endTime", Instant.parse("2026-12-21T10:00:00Z"));
        String sql = MapperTestSupport.sql(config, statement, params);
        assertTrue(sql, sql.contains("s.mall_id = ? and s.merchant_id = ? and s.external_goods_id = ?"));
        assertTrue(sql, sql.contains("a.status = 1 and coalesce(a.opening_enabled, 1) = 1"));
        assertTrue(sql, sql.contains("a.start_time < ? and a.end_time > ?"));
        assertEquals(List.of("owner.mallId", "owner.merchantId", "goodsId", "source", "channel",
                        "endTime", "startTime"), config.getMappedStatement(statement).getBoundSql(params)
                .getParameterMappings().stream().map(mapping -> mapping.getProperty()).toList());
    }

}
