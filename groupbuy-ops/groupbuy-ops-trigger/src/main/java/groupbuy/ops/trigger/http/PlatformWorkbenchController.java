package groupbuy.ops.trigger.http;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.workbench.dto.OperationsWorkbenchDTO.*;
import groupbuy.ops.cases.workbench.PlatformWorkbenchCase;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 团一团运营首页的汇总和滚动待办队列。 */
@RestController
@RequestMapping(PlatformWorkbenchController.BASE)
public class PlatformWorkbenchController {
    public static final String BASE = "/ops/api/v1/workbench";
    private final PlatformWorkbenchCase workbench;

    public PlatformWorkbenchController(PlatformWorkbenchCase workbench) {
        this.workbench = workbench;
    }

    @GetMapping
    public ResponseEntity<Response<Inbox>> inbox() {
        var result = workbench.inbox(OpsSessionInterceptor.requireExternalIdentity());
        return ok(new Inbox(result.pendingReview(), result.pendingActivation()));
    }

    @GetMapping("/queue")
    public ResponseEntity<Response<QueuePage>> queue(@RequestParam("status") String status,
            @RequestParam(value = "afterId", required = false) String afterId,
            @RequestParam(value = "limit", defaultValue = "20") int limit) {
        var result = workbench.queue(OpsSessionInterceptor.requireExternalIdentity(), status, afterId, limit);
        return ok(new QueuePage(result.items().stream().map(item ->
                new QueueItem(item.id(), item.name(), item.applicantName(), item.queuedAt())).toList(), result.nextAfterId()));
    }

    private static <T> ResponseEntity<Response<T>> ok(T result) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(result));
    }
}
