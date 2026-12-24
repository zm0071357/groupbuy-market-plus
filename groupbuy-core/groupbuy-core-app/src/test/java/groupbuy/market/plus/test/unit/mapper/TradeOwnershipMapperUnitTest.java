package groupbuy.market.plus.test.unit.mapper;

import org.apache.ibatis.session.Configuration;
import org.junit.Before;
import org.junit.Test;

import java.util.Date;
import java.util.Map;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;

/** 验证商城交易的查询、结算和超时在 SQL 层携带归属。 */
public class TradeOwnershipMapperUnitTest {

    private static final String MAPPER = "groupbuy.market.plus.infrastructure.dao.";
    private final Map<String, Object> scope = Map.of(
            "mallId", "mall-a", "merchantId", "seller-a", "outTradeNo", "10001",
            "teamId", "TEAM-1", "orderId", "ORDER-1", "outTradeNoPayTime", new Date());
    private Configuration configuration;

    @Before
    public void load() throws Exception {
        configuration = MapperTestSupport.parse("mybatis/mapper/group_buy_team_order_mapper.xml",
                "mybatis/mapper/group_buy_team_mapper.xml", "mybatis/mapper/invite_mapper.xml");
    }

    @Test
    public void scopedOrderAndTeamReadsRequireBothOwners() {
        String order = sql("GroupBuyTeamOrderDao.findMallOrder", scope);
        String team = sql("GroupBuyTeamDao.getScopedTeam", scope);
        assertTrue(order.contains("mall_id = ? and merchant_id = ? and out_trade_no = ?"));
        assertTrue(team.contains("team_id = ? and mall_id = ? and merchant_id = ?"));
    }

    @Test
    public void replayReadsPersistedShopAndOrderInTheSameMallOrderQuery() {
        var statement = configuration.getMappedStatement(MAPPER + "GroupBuyTeamOrderDao.findMallOrderForReplay");
        var bound = statement.getBoundSql(scope);
        assertTrue(sql("GroupBuyTeamOrderDao.findMallOrderForReplay", scope)
                .contains("from group_buy_team_order where mall_id = ? and out_trade_no = ?"));
        assertEquals(java.util.List.of("mallId", "outTradeNo"),
                bound.getParameterMappings().stream().map(mapping -> mapping.getProperty()).toList());
    }

    @Test
    public void savesMallMqDestinationAndLoadsItForTerminalEvents() {
        String dao = MAPPER + "GroupBuyTeamDao.";
        var insert = configuration.getMappedStatement(dao + "insert").getBoundSql(scope);
        var fields = insert.getParameterMappings().stream().map(mapping -> mapping.getProperty()).toList();
        int channel = fields.indexOf("notifyType");
        assertEquals(java.util.List.of("notifyType", "notifyUrl", "notifyMQ", "notifyExchange"),
                fields.subList(channel, channel + 4));
        assertTrue(sql("GroupBuyTeamDao.getScopedTeamForUpdate", scope)
                .contains("notify_type, notify_url, notify_mq, notify_exchange"));
        assertTrue(sql("GroupBuyTeamDao.listScopedTeamsReadyToFail",
                Map.of("timeoutTeamIdList", java.util.List.of("TEAM-1")))
                .contains("t.notify_type, t.notify_url, t.notify_mq, t.notify_exchange"));
    }

    @Test
    public void scopedSettlementUsesInternalIdAndExpectedState() {
        String updated = sql("GroupBuyTeamOrderDao.updateScopedOrderStatusComplete", scope);
        assertTrue(updated.contains("order_id = ? and team_id = ? and mall_id = ? and merchant_id = ?"));
        assertTrue(updated.contains("status = 0"));
    }

    @Test
    public void timeoutProjectionIncludesOwnershipAndInternalOrderId() {
        String timeout = sql("GroupBuyTeamOrderDao.getTimeoutOrderPage",
                Map.of("timeoutTeamIdList", java.util.List.of("TEAM-1"), "afterOrderId", 14L, "limit", 100));
        assertTrue(timeout.contains("order_id"));
        assertTrue(timeout.contains("mall_id"));
        assertTrue(timeout.contains("merchant_id"));
        assertTrue(timeout.contains("t.virtual_completion_blocked = 1"));
        assertTrue(timeout.contains("t.complete_count < t.minimum_real_paid_count"));
        assertTrue(timeout.contains("o.id > ?"));
        assertTrue(timeout.contains("order by o.id limit ?"));
    }

    @Test
    public void timeoutTeamPageUsesTheFixedDeadlineAndPrimaryKeyCursor() {
        String timeout = sql("GroupBuyTeamDao.getTimeoutTeamPage", Map.of(
                "cutoff", new Date(2000), "afterDeadline", new Date(1000), "afterTeamId", 14L, "limit", 100));
        assertTrue(timeout.contains("status = 0 and payment_report_deadline <= ?"));
        assertTrue(timeout.contains("payment_report_deadline > ? or (payment_report_deadline = ? and id > ?)"));
        assertTrue(timeout.contains("order by payment_report_deadline, id limit ?"));
    }

    @Test
    public void scopedUnpaidCancellationBindsCloseStateAndOwnership() {
        Map<String, Object> order = new java.util.HashMap<>(scope);
        order.put("targetStatus", 3);
        var statement = configuration.getMappedStatement(MAPPER + "GroupBuyTeamOrderDao.updateOrderStatusRefund");
        var bound = statement.getBoundSql(order);

        assertEquals("targetStatus", bound.getParameterMappings().get(0).getProperty());
        assertTrue(bound.getSql().replaceAll("\\s+", " ")
                .contains("and team_id = ? and mall_id = ? and merchant_id = ?"));
    }

    @Test
    public void historicalRefundWriteCannotMatchScopedOrder() {
        String historical = sql("GroupBuyTeamOrderDao.updateRefundNoAndRefundTime", scope);
        assertTrue(historical.contains("mall_id = '' and merchant_id = ''"));
    }

    private String sql(String name, Object param) {
        return MapperTestSupport.sql(configuration, MAPPER + name, param);
    }
}
