package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.test.unit.mapper.MapperTestSupport;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 验证商城外部回调的隔离、投递和退款结果条件。 */
public class MallNotifyMapperUnitTest {
    private static final String DAO = "groupbuy.market.plus.infrastructure.dao.MallNotifyTaskDao.";
    private static final String DUE = "(next_notify_at is null or next_notify_at <= utc_timestamp(3))";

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
    public void pagesRegisteredMallsThroughTwoBoundedCursorRanges() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        Map<String, Object> args = Map.of("afterMallId", "mall-b", "limit", 20);
        assertTrue("轮询须先按已登记的商城分页", mapper.hasStatement(DAO + "listDispatchMalls"));
        String sql = MapperTestSupport.sql(mapper, DAO + "listDispatchMalls", args);
        assertTrue(sql, sql.contains("from group_buy_mall where mall_id > ? order by mall_id limit ?"));
        assertTrue(sql, sql.contains("from group_buy_mall where mall_id <= ? order by mall_id limit ?"));
        assertTrue(sql, sql.contains("order by case when mall_id > ? then 0 else 1 end, mall_id limit ?"));
        assertFalse(sql, sql.contains("enabled"));
        assertEquals(List.of("afterMallId", "limit", "afterMallId", "limit", "afterMallId", "limit"),
                mapper.getMappedStatement(DAO + "listDispatchMalls").getBoundSql(args).getParameterMappings().stream()
                        .map(ParameterMapping::getProperty).toList());
        String first = MapperTestSupport.sql(mapper, DAO + "listDispatchMalls", Map.of("limit", 20));
        assertEquals("select mall_id from group_buy_mall order by mall_id limit ?", first.trim());
    }

    @Test
    public void scansDueTasksByChannelWithAnIndependentLimitForEachMall() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        Map<String, Object> args = Map.of("notifyType", "MQ", "mallIds", List.of("mall-b", "mall-c"), "perMallLimit", 3);
        String sql = MapperTestSupport.sql(mapper, DAO + "listPending", args);
        String[] mallQueries = sql.split("union all");
        assertEquals(sql, 2, mallQueries.length);
        for (String query : mallQueries) {
            assertTrue(query, query.contains("where mall_id = ? and notify_type = ? and mall_event_id is not null"));
            assertTrue(query, query.contains("notify_status in (0, 2)"));
            assertTrue(query, query.contains(DUE));
            assertTrue(query, query.contains("order by id limit ?"));
        }
        assertTrue(sql, sql.endsWith("order by mall_id, id"));
        var bound = mapper.getMappedStatement(DAO + "listPending").getBoundSql(args);
        assertEquals(List.of("mall-b", "MQ", 3, "mall-c", "MQ", 3), bound.getParameterMappings().stream()
                .map(ParameterMapping::getProperty)
                .map(property -> bound.hasAdditionalParameter(property) ? bound.getAdditionalParameter(property) : args.get(property))
                .toList());
    }

    @Test
    public void rechecksThatTheTaskIsStillPendingAndDueBeforeDelivery() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        String sql = MapperTestSupport.sql(mapper, DAO + "findPending", Map.of("eventId", "evt"));
        assertTrue(sql, sql.contains("where mall_event_id = ? and notify_status in (0, 2)"));
        assertTrue(sql, sql.contains(DUE));
        assertTrue(sql, sql.contains("select mall_event_id, mall_id, notify_count"));
        assertFalse(sql, sql.substring(sql.indexOf("where")).contains("notify_count"));
    }

    @Test
    public void startsOnlyDueTasksAndReservesAnAttemptBeforeSending() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        Map<String, Object> args = Map.of("eventId", "evt", "expectedNotifyCount", 4, "recoveryDelaySeconds", 60);
        assertTrue("投递前须先保留本次尝试", mapper.hasStatement(DAO + "startDelivery"));
        String sql = MapperTestSupport.sql(mapper, DAO + "startDelivery", args);
        assertTrue(sql, sql.contains("set notify_status = 2, notify_count = notify_count + 1"));
        assertTrue(sql, sql.contains("next_notify_at = date_add(utc_timestamp(3), interval ? second)"));
        assertTrue(sql, sql.contains("where mall_event_id = ? and notify_count = ? and notify_status in (0, 2)"));
        assertTrue(sql, sql.contains(DUE));
        assertEquals(List.of("recoveryDelaySeconds", "eventId", "expectedNotifyCount"),
                mapper.getMappedStatement(DAO + "startDelivery").getBoundSql(args).getParameterMappings().stream()
                        .map(ParameterMapping::getProperty).toList());
    }

    @Test
    public void deliveryUpdateChecksTheReservedAttemptAndKeepsItsCount() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        Map<String, Object> args = new HashMap<>(Map.of("eventId", "evt", "expectedNotifyCount", 2,
                "status", 2, "retryDelaySeconds", 30));
        String sql = MapperTestSupport.sql(mapper, DAO + "updateDelivery", args);
        assertFalse(sql, sql.substring(0, sql.indexOf("where")).contains("notify_count"));
        assertTrue(sql, sql.contains("next_notify_at = date_add(utc_timestamp(3), interval ? second)"));
        assertTrue(sql, sql.contains("where mall_event_id = ? and notify_status in (0, 2) and notify_count = ?"));
        assertEquals(List.of("status", "retryDelaySeconds", "eventId", "expectedNotifyCount"),
                mapper.getMappedStatement(DAO + "updateDelivery").getBoundSql(args).getParameterMappings().stream()
                        .map(ParameterMapping::getProperty).toList());
        args.put("status", 1);
        args.put("retryDelaySeconds", null);
        String completed = MapperTestSupport.sql(mapper, DAO + "updateDelivery", args);
        assertTrue(completed, completed.contains("next_notify_at = null"));
    }

    @Test
    public void manualRetryResetsAttemptsAndBackoffForFailedMallEvents() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        String retry = MapperTestSupport.sql(mapper, DAO + "retry", Map.of("mallId", "mall-b", "eventId", "evt"));
        assertTrue(retry, retry.contains("set notify_status = 2, notify_count = 0, next_notify_at = null, update_time = now()"));
        assertTrue(retry.contains("mall_id = ? and mall_event_id = ? and notify_status = 3"));
    }

    @Test
    public void savesAndReadsTheOriginalNotificationDestination() throws Exception {
        Configuration mapper = MapperTestSupport.parse("mybatis/mapper/mall_notify_task_mapper.xml");
        var insert = mapper.getMappedStatement(DAO + "enqueue").getBoundSql(Map.of(
                "notifyType", "MQ", "notifyExchange", "mall-a.events", "notifyMQ", "team.result"));
        assertEquals(List.of("notifyType", "notifyUrl", "notifyMQ", "notifyExchange"),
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
                MapperTestSupport.sql(mapper, DAO + "listPending",
                        Map.of("notifyType", "HTTP", "mallIds", List.of("mall-b"), "perMallLimit", 3))
                        .contains(eventTypes));
        assertTrue("投递前须能读取关单任务",
                MapperTestSupport.sql(mapper, DAO + "findPending", "MALL_CLOSE:ORDER1").contains(eventTypes));
        assertTrue("失败后须允许按商城和事件编号重试关单任务",
                MapperTestSupport.sql(mapper, DAO + "retry",
                        Map.of("mallId", "mall-a", "eventId", "MALL_CLOSE:ORDER1")).contains(eventTypes));
    }
}
