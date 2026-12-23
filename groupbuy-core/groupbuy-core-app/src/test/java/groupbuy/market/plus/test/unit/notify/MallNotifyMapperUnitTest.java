package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.test.unit.mapper.MapperTestSupport;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** 验证商城外部回调的隔离、投递和退款结果条件。 */
public class MallNotifyMapperUnitTest {
    private static final String DAO = "groupbuy.market.plus.infrastructure.dao.MallNotifyTaskDao.";

    @Test
    public void refundResultUsesOwnerAndPendingState() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        String sql = MapperTestSupport.sql(mapper, DAO + "completeRefund",
                Map.of("mallId", "mall-a", "merchantId", "merchant-1", "eventId", "MALL_REFUND:ORDER1",
                        "outTradeNo", "same-order", "status", "SUCCEEDED", "outRefundNo", "R1",
                        "completedAt", new java.util.Date()));
        assertTrue(sql.contains("mall_id = ? and merchant_id = ?"));
        assertTrue(sql.contains("mall_event_id = ?"));
        assertTrue(sql.contains("mall_out_trade_no = ?"));
        assertTrue(sql.contains("refund_result_status = 'PENDING'"));
    }

    @Test
    public void pendingAndManualRetryOnlyReadMallEvents() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        String pending = MapperTestSupport.sql(mapper, DAO + "listPending", 20);
        assertTrue(pending.contains("mall_event_id is not null"));
        assertTrue(pending.contains("notify_status in (0, 2)"));
        String retry = MapperTestSupport.sql(mapper, DAO + "retry", Map.of("mallId", "mall-b", "eventId", "evt"));
        assertTrue(retry.contains("mall_id = ? and mall_event_id = ? and notify_status = 3"));
    }

    @Test
    public void savesAndReadsTheOriginalNotificationDestination() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        var insert = mapper.getMappedStatement(DAO + "enqueue").getBoundSql(Map.of(
                "notifyType", "MQ", "notifyExchange", "mall-a.events", "notifyMQ", "team.result"));
        assertEquals(java.util.List.of("notifyType", "notifyUrl", "notifyMQ", "notifyExchange"),
                insert.getParameterMappings().stream().map(ParameterMapping::getProperty)
                        .filter(property -> property.startsWith("notify")).toList());
        for (String statement : new String[]{"findForUpdate", "findPending"}) {
            String sql = MapperTestSupport.sql(mapper, DAO + statement, "MALL_TEAM:TEAM1");
            assertTrue(sql, sql.contains("notify_type, notify_url, notify_mq, notify_exchange"));
        }
    }

    @Test
    public void closeOrderEventsAreEligibleForDeliveryAndRetry() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        String eventTypes = "task_type in (6, 7, 9)";
        assertTrue("扫描须包含虚拟成团后的关单任务",
                MapperTestSupport.sql(mapper, DAO + "listPending", 20).contains(eventTypes));
        assertTrue("投递前须能读取关单任务",
                MapperTestSupport.sql(mapper, DAO + "findPending", "MALL_CLOSE:ORDER1").contains(eventTypes));
        assertTrue("失败后须允许按商城和事件编号重试关单任务",
                MapperTestSupport.sql(mapper, DAO + "retry",
                        Map.of("mallId", "mall-a", "eventId", "MALL_CLOSE:ORDER1")).contains(eventTypes));
    }
}
