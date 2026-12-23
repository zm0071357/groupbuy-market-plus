package groupbuy.market.plus.test.unit.mapper;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.ShopWorkspaceDao;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 校验工作区 SQL 始终绑定商城和店铺，并限制组队和订单范围。 */
public class ShopWorkspaceMapperUnitTest {

    @Test
    public void allQueriesAreScopedAndOrdersDoNotSelectCustomerFields() throws Exception {
        var configuration = MapperTestSupport.parse("mybatis/mapper/shop_workspace_mapper.xml");
        String prefix = ShopWorkspaceDao.class.getName() + ".";
        var values = Map.of("owner", ActivityOwnerVO.merchant("mall-a", "shop-1"), "activityId", 11L,
                "activityIds", List.of(11L, 12L), "teamId", "team-1", "offset", 0L, "limit", 21);
        for (String query : List.of("activities", "activity", "products", "teams", "team", "teamStatistics", "orders")) {
            var sql = configuration.getMappedStatement(prefix + query).getBoundSql(values);
            var properties = sql.getParameterMappings().stream().map(mapping -> mapping.getProperty()).toList();
            assertTrue(query, properties.containsAll(List.of("owner.mallId", "owner.merchantId")));
        }

        String orders = MapperTestSupport.sql(configuration, prefix + "orders", values);
        assertTrue(orders.contains("activity_id = ? and team_id = ?"));
        assertTrue(orders.contains("order by id desc limit ? offset ?"));
        assertFalse(orders.contains("user_id"));
        assertFalse(orders.contains("pay_price"));

        String team = MapperTestSupport.sql(configuration, prefix + "team", values);
        assertTrue(team.contains("activity_id = ? and team_id = ?"));
        assertTrue(team.contains("virtual_completed_count"));

        String statistics = MapperTestSupport.sql(configuration, prefix + "teamStatistics", values);
        assertTrue(statistics.contains("t.activity_id = ?"));
        assertTrue(statistics.contains("t.status in (1, 3)"));
        assertTrue(statistics.contains("t.virtual_completed = 1"));
        assertFalse(statistics.contains("limit"));
    }
}
