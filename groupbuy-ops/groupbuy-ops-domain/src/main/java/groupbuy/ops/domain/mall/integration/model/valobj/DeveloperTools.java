package groupbuy.ops.domain.mall.integration.model.valobj;

import java.time.Instant;
import java.util.List;

/** 联调和排查使用的最少业务数据。协议外的错误、会话和请求正文不进入记录。 */
public final class DeveloperTools {
    private DeveloperTools() {}
    public record Result(String requestId,String operation,boolean passed,String code,
                         Integer httpStatus,long elapsedMs,String summary) {}
    public record Check(String operation,boolean configured,boolean required,Boolean passed,String code,Instant checkedAt) {}
    public record Call(long id,String kind,String operation,String requestId,String relatedId,
                       boolean testMode,boolean succeeded,String code,Integer httpStatus,int elapsedMs,Integer attempt,
                       String outTradeNo,String orderId,String teamId,String eventId,Instant createdAt) {}
    public record Filter(String kind,String operation,Boolean passed,Boolean testMode,String keyType,String key,long before,
                         int limit,Instant since) {}
}
