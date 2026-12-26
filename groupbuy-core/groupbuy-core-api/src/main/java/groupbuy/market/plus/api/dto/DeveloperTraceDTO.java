package groupbuy.market.plus.api.dto;

import java.time.Instant;
import java.util.List;

/** 管理服务的只读交易状态。 */
public record DeveloperTraceDTO(Team team,List<Order> orders,List<Task> tasks,boolean truncated) {
    public record Team(String teamId,int status,int targetCount,int completeCount,int lockCount,
                       boolean virtualCompleted,Instant createdAt,Instant changedAt,Instant deadline) {}
    public record Order(String outTradeNo,String orderId,int status,Instant createdAt,Instant paidAt,Instant refundAt) {}
    public record Task(String eventId,int taskType,int status,int attempts,Instant createdAt,Instant changedAt,Instant nextAt) {}
}
