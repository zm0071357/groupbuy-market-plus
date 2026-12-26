package groupbuy.market.plus.domain.trade.adapter.repository;

import java.time.Instant;
import java.util.List;

/** 只读交易快照，按商城查询，禁止带出用户信息、通知地址或回调正文。 */
public interface TradeTraceRepository {
    Snapshot find(String mallId,String type,String key);

    record Team(String teamId,int status,int targetCount,int completeCount,int lockCount,
                boolean virtualCompleted,Instant createdAt,Instant changedAt,Instant deadline) {}
    record Order(String outTradeNo,String orderId,int status,Instant createdAt,Instant paidAt,Instant refundAt) {}
    record Task(String eventId,int taskType,int status,int attempts,Instant createdAt,Instant changedAt,Instant nextAt) {}
    record Snapshot(Team team,List<Order> orders,List<Task> tasks,boolean truncated) {}
}
