package groupbuy.market.plus.test.unit.mapper;

import org.junit.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OperationsWorkbenchMapperUnitTest {
    private static final String MAPPER = "groupbuy.market.plus.infrastructure.dao.OperationsWorkbenchDao.";

    @Test
    public void orderBrowsingAndExactLookupAreAlwaysMallScoped() throws Exception {
        var configuration = MapperTestSupport.parse("mybatis/mapper/operations_workbench_mapper.xml");
        var query = new HashMap<>(Map.<String, Object>of("mallId", "mall-a", "merchantId", "shop-1",
                "activityId", 10L, "teamId", "team-1", "status", 1, "from", Instant.EPOCH,
                "to", Instant.EPOCH.plusSeconds(1), "limit", 11, "offset", 0L));
        var values = Map.of("query", query, "now", Instant.EPOCH);
        var browsed = MapperTestSupport.sql(configuration, MAPPER + "orders", values);
        assertTrue(browsed.contains("o.mall_id = ?"));
        assertTrue(browsed.contains("o.merchant_id = ?"));
        assertTrue(browsed.contains("o.create_time >= ?"));
        assertTrue(browsed.contains("o.create_time < ?"));
        assertTrue(browsed.contains("order by o.create_time desc, o.id desc"));
        assertFalse(browsed.contains("user_id"));

        query.put("outTradeNo", "Old-order");
        var exact = MapperTestSupport.sql(configuration, MAPPER + "orders", values);
        assertTrue(exact.contains("o.mall_id = ?"));
        assertTrue(exact.contains("o.merchant_id = ?"));
        assertTrue(exact.contains("o.out_trade_no = ?"));
        assertFalse(exact.contains("o.create_time >= ?"));
        assertFalse(exact.contains("o.create_time < ?"));
    }

    @Test
    public void currentTeamsMustHaveAnUnexpiredDeadlineAndCurrentActivitiesMustBeOpen() throws Exception {
        var configuration = MapperTestSupport.parse("mybatis/mapper/operations_workbench_mapper.xml");
        var values = Map.of("mallId", "mall-a", "merchantIds", List.of("shop-1", "shop-2"), "now", Instant.EPOCH);
        var teams = MapperTestSupport.sql(configuration, MAPPER + "activeTeams", values);
        var activities = MapperTestSupport.sql(configuration, MAPPER + "activeActivities", values);
        assertTrue(teams.contains("mall_id = ? and merchant_id in"));
        assertTrue(teams.contains("status = 0 and end_time > ?"));
        assertTrue(activities.contains("mall_id = ? and merchant_id in"));
        assertTrue(activities.contains("opening_enabled"));
        assertTrue(activities.contains("start_time <= ? and end_time > ?"));
    }

    @Test
    public void teamStatisticsCountVirtualCompletionsAcrossTheScopedRangeWithoutPagination() throws Exception {
        var configuration = MapperTestSupport.parse("mybatis/mapper/operations_workbench_mapper.xml");
        var query = Map.of("mallId", "mall-a", "merchantId", "shop-1", "activityId", 10L, "teamId", "team-1",
                "status", 1, "from", Instant.EPOCH, "to", Instant.EPOCH.plusSeconds(60), "limit", 10, "offset", 10L);
        var sql = MapperTestSupport.sql(configuration, MAPPER + "teamStatistics", Map.of("query", query));
        assertTrue(sql.contains("t.mall_id = ?"));
        assertTrue(sql.contains("t.merchant_id = ?"));
        assertTrue(sql.contains("t.activity_id = ?"));
        assertTrue(sql.contains("t.team_id = ?"));
        assertTrue(sql.contains("t.start_time >= ?"));
        assertTrue(sql.contains("t.start_time < ?"));
        assertTrue(sql.contains("t.status in (1, 3)"));
        assertTrue(sql.contains("t.virtual_completed = 1"));
        assertFalse(sql.contains("and t.status = ?"));
        assertFalse(sql.contains("limit"));
    }
}
