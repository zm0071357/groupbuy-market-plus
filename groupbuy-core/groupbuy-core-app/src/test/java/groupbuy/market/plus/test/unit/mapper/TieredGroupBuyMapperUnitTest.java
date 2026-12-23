package groupbuy.market.plus.test.unit.mapper;

import groupbuy.market.plus.infrastructure.dao.ActivityAdminDao;
import groupbuy.market.plus.infrastructure.dao.CustomerRuleDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao;
import groupbuy.market.plus.infrastructure.dao.SCSkuActivityDao;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeam;
import groupbuy.market.plus.infrastructure.dao.po.SCSkuActivity;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** 验证持久化映射读写档位，并继续按组队目标人数更新锁单量和成团状态。 */
public class TieredGroupBuyMapperUnitTest {

    @Test
    public void mapsScopedRuleAndPersistsBothTeamSnapshotFields() throws Exception {
        var configuration = MapperTestSupport.parse("mybatis/mapper/customer_rule_mapper.xml",
                "mybatis/mapper/group_buy_team_mapper.xml");
        var rule = configuration.getMappedStatement(CustomerRuleDao.class.getName() + ".find")
                .getBoundSql(Map.of("mallId", "mall-a"));
        assertTrue(rule.getSql().contains("ops_mall_customer_rule"));
        assertEquals(List.of("mallId"), rule.getParameterMappings().stream().map(mapping -> mapping.getProperty()).toList());

        String prefix = GroupBuyTeamDao.class.getName() + ".";
        var owner = Map.of("mallId", "mall-a", "merchantId", "shop-a");
        var list = Map.of("owner", owner, "teamIdList", List.of("team-a"), "limitCount", 1);
        for (String query : List.of("getScopedTeam", "getTeamById", "getUserTeam", "getRandomTeam")) {
            assertTrue(MapperTestSupport.sql(configuration, prefix + query, list)
                    .contains("customer_new_days, customer_max_completed_orders"));
        }
        var snapshotParameters = configuration.getMappedStatement(prefix + "insert")
                .getBoundSql(GroupBuyTeam.builder().customerNewDays(14).customerMaxCompletedOrders(0).build())
                .getParameterMappings().stream()
                .map(mapping -> mapping.getProperty())
                .filter(name -> name.startsWith("customer"))
                .toList();
        assertEquals(List.of("customerNewDays", "customerMaxCompletedOrders"), snapshotParameters);
    }

    @Test
    public void mapsBothActivityThresholdFieldsForReadAndWrite() throws Exception {
        var configuration = MapperTestSupport.parse("mybatis/mapper/sku_mapper.xml",
                "mybatis/mapper/sc_sku_activity_mapper.xml", "mybatis/mapper/activity_admin_mapper.xml");
        var owner = Map.of("mallId", "mall-a", "merchantId", "shop-a");
        var lookup = Map.of("owner", owner, "goodsId", "sku-a");
        String sql = MapperTestSupport.sql(configuration,
                SCSkuActivityDao.class.getName() + ".getScopedActivityMapping", lookup);
        assertTrue(sql.contains("m.customer_new_days, m.customer_max_completed_orders"));

        var mapping = Map.of("owner", owner, "mapping", SCSkuActivity.builder()
                .customerNewDays(3).customerMaxCompletedOrders(0).build());
        for (String operation : List.of("insertMapping", "replaceInactiveMapping")) {
            var parameters = configuration.getMappedStatement(ActivityAdminDao.class.getName() + "." + operation)
                    .getBoundSql(mapping).getParameterMappings().stream().map(item -> item.getProperty()).toList();
            assertTrue(parameters.containsAll(List.of("mapping.customerNewDays", "mapping.customerMaxCompletedOrders")));
        }
    }

    @Test
    public void persistsTierAndUsesTeamTargetForStockAndSettlement() throws Exception {
        Configuration configuration = MapperTestSupport.parse("mybatis/mapper/sc_sku_activity_mapper.xml",
                "mybatis/mapper/group_buy_team_mapper.xml");
        String activityMapper = SCSkuActivityDao.class.getName() + ".";
        String teamMapper = GroupBuyTeamDao.class.getName() + ".";

        String findActivity = MapperTestSupport.sql(configuration, activityMapper + "getSCSkuActivityByIdWithSC",
                new SCSkuActivity());
        assertTrue(findActivity.contains("tiers_json"));
        String findTeam = MapperTestSupport.sql(configuration, teamMapper + "getTeamById", "TEAM001");
        assertTrue(findTeam.contains("tier_id, source, channel, original_price, pay_price, target_count"));
        assertTrue(configuration.getMappedStatement(teamMapper + "insert").getBoundSql(new GroupBuyTeam())
                .getParameterMappings().stream().anyMatch(mapping -> "tierId".equals(mapping.getProperty())));

        assertTrue(MapperTestSupport.sql(configuration, teamMapper + "updateLockCount", "TEAM001")
                .contains("lock_count < target_count"));
        assertTrue(MapperTestSupport.sql(configuration, teamMapper + "updateTeamStatusComplete", "TEAM001")
                .contains("complete_count = target_count"));
    }
}
