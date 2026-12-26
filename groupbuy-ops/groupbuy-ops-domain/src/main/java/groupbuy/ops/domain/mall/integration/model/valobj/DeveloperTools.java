package groupbuy.ops.domain.mall.integration.model.valobj;

import java.time.Instant;
import java.util.List;

/** 联调和排查使用的最少业务数据。协议外的错误、会话和请求正文不进入记录。 */
public final class DeveloperTools {
    private DeveloperTools() {}
    public record Probe(String operation,String shopId,String operatorId,String sessionId,
                        String keyword,String skuId,String userId) {
        @Override public String toString() { return "Probe[protected]"; }
    }
    public record Result(String requestId,String operation,boolean passed,String code,
                         Integer httpStatus,long elapsedMs,String summary) {}
    public record State(boolean signingReady,boolean testConfigured,boolean testApproved,String testUrl) {}
    public record ProfileCheck(Integer httpStatus,String code,List<String> fields) {}
    public record Step(String eventId,String action,List<String> orders,int httpStatus,String code,long elapsedMs) {}
    public record Check(String operation,boolean configured,boolean required,Boolean passed,String code,Instant checkedAt) {}
    public record Readiness(boolean signingReady,boolean testConfigured,boolean testApproved,Instant lastAuthenticatedAt,List<Check> checks) {}
    public record Call(long id,String kind,String operation,String requestId,String relatedId,
                       boolean testMode,boolean succeeded,String code,Integer httpStatus,int elapsedMs,Integer attempt,
                       String outTradeNo,String orderId,String teamId,String eventId,Instant createdAt) {}
    public record Filter(String kind,String operation,Boolean passed,Boolean testMode,String keyType,String key,long before,
                         int limit,Instant since) {}
    public record Page(List<Call> items,String nextBefore) {}
    public record Team(String teamId,int status,int targetCount,int completeCount,int lockCount,
                       boolean virtualCompleted,Instant createdAt,Instant changedAt,Instant deadline) {}
    public record Order(String outTradeNo,String orderId,int status,Instant createdAt,Instant paidAt,Instant refundAt) {}
    public record Task(String eventId,int taskType,int status,int attempts,Instant createdAt,Instant changedAt,Instant nextAt) {}
    public record Snapshot(Team team,List<Order> orders,List<Task> tasks,boolean truncated) {}
    public record Trace(Snapshot snapshot,Page calls) {}
}
