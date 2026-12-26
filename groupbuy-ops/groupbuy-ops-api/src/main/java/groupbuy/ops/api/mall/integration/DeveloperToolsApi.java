package groupbuy.ops.api.mall.integration;

import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.List;
import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 商城开发者联调、追踪和日志。所有路径均需本人会话。 */
@RequestMapping(DeveloperMallApi.BASE+"/{mallId}/tools")
public interface DeveloperToolsApi {
    @GetMapping("/readiness")
    ResponseEntity<Response<Readiness>> readiness(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String id);

    @GetMapping("/target")
    ResponseEntity<Response<Target>> target(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String id);

    @PutMapping("/target")
    ResponseEntity<Response<Target>> saveTarget(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String id,
                                                @Valid @RequestBody TargetInput input);
    @PostMapping("/probe")
    ResponseEntity<Response<ProbeResult>> probe(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String id,
                                               @Valid @RequestBody ProbeInput input);
    @PostMapping("/simulate")
    ResponseEntity<Response<List<Step>>> simulate(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String id,
                                                  @Valid @RequestBody Scenario input);
    @GetMapping("/logs")
    ResponseEntity<Response<Page>> logs(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String id,
            @RequestParam("kind") String kind, @RequestParam(value="operation",required=false) String operation,
            @RequestParam(value="passed",required=false) Boolean passed,@RequestParam(value="test",required=false) Boolean test,
            @RequestParam(value="keyType",required=false) String type,@RequestParam(value="key",required=false) String key,
            @RequestParam(value="before",defaultValue="0") long before,@RequestParam(value="limit",defaultValue="30") int limit,
            @RequestParam(value="days",defaultValue="0") int days);
    @GetMapping("/trace")
    ResponseEntity<Response<Trace>> trace(@PathVariable("mallId") @Pattern(regexp=MALL_ID_PATTERN) String id,
            @RequestParam("keyType") String type,@RequestParam("key") String key,
            @RequestParam(value="before",defaultValue="0") long before,@RequestParam(value="limit",defaultValue="30") int limit);

    /** 空串显式清除已登记的专用测试地址。 */
    record TargetInput(@NotNull @Size(max=1024) String testUrl) {}
    record Target(boolean testConfigured,boolean testApproved,String testUrl) {}
    record Scenario(@NotBlank @Size(max=40) String scenario) {}
    record ProbeInput(@NotBlank @Size(max=32) String operation,@Size(max=256) String shopId,
                      @Size(max=256) String operatorId,@Size(max=256) String sessionId,
                      @Size(max=64) String keyword,@Size(max=32) String skuId,@Size(max=32) String userId) {
        @Override public String toString() { return "ProbeInput[protected]"; }
    }
    record ProbeResult(String requestId,String operation,boolean passed,String code,Integer httpStatus,long elapsedMs,String summary) {}
    record Step(String eventId,String action,List<String> orders,int httpStatus,String code,long elapsedMs) {}
    record Check(String operation,boolean configured,boolean required,Boolean passed,String code,Instant checkedAt) {}
    record Readiness(boolean signingReady,boolean testConfigured,boolean testApproved,Instant lastAuthenticatedAt,List<Check> checks) {}
    record Entry(String id,String kind,String operation,String requestId,String relatedId,
                 boolean testMode,boolean succeeded,String code,Integer httpStatus,int elapsedMs,Integer attempt,
                 String outTradeNo,String orderId,String teamId,String eventId,Instant createdAt) {}
    record Page(List<Entry> items,String nextBefore) {}
    record Team(String teamId,int status,int targetCount,int completeCount,int lockCount,boolean virtualCompleted,
                Instant createdAt,Instant changedAt,Instant deadline) {}
    record Order(String outTradeNo,String orderId,int status,Instant createdAt,Instant paidAt,Instant refundAt) {}
    record Task(String eventId,int taskType,int status,int attempts,Instant createdAt,Instant changedAt,Instant nextAt) {}
    record Trace(Team team,List<Order> orders,List<Task> tasks,boolean truncated,Page calls) {}
}
