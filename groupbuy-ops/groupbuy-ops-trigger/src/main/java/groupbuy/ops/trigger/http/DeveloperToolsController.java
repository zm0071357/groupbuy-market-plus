package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.integration.DeveloperToolsApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.integration.DeveloperIntegrationCase;
import groupbuy.ops.cases.mall.integration.DeveloperLogCase;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

/** 联调与日志分权，凭据和用户资料不进入响应。 */
@MerchantFeatureComponent
@MerchantApiEndpoint
@RestController
@RequiredArgsConstructor
public class DeveloperToolsController implements DeveloperToolsApi {
    private final DeveloperIntegrationCase integration;
    private final DeveloperLogCase logs;

    private long actor() { return MerchantSessionInterceptor.requireIdentity().requireMallApplicantId(); }

    @Override public ResponseEntity<Response<Readiness>> readiness(String id) {
        var status = integration.readiness(actor(),id);
        return result(new Readiness(status.signingReady(),status.testConfigured(),status.testApproved(),status.lastAuthenticatedAt(),
                status.checks().stream().map(c -> new Check(c.operation(),c.configured(),c.required(),c.passed(),c.code(),c.checkedAt())).toList()));
    }

    @Override public ResponseEntity<Response<Target>> target(String id) { return result(targetView(integration.target(actor(),id))); }
    @Override public ResponseEntity<Response<Target>> saveTarget(String id,TargetInput input) {
        return result(targetView(integration.configure(actor(),id,input.testUrl())));
    }

    @Override public ResponseEntity<Response<ProbeResult>> probe(String id,ProbeInput input) {
        var probe = new DeveloperTools.Probe(input.operation(),input.shopId(),input.operatorId(),input.sessionId(),
                input.keyword(),input.skuId(),input.userId());
        var r = integration.probe(actor(),id,probe);
        return result(new ProbeResult(r.requestId(),r.operation(),r.passed(),r.code(),r.httpStatus(),r.elapsedMs(),r.summary()));
    }

    @Override public ResponseEntity<Response<List<Step>>> simulate(String id,Scenario input) {
        return result(integration.simulate(actor(),id,input.scenario()).stream().map(step ->
                new Step(step.eventId(),step.action(),step.orders(),step.httpStatus(),step.code(),step.elapsedMs())).toList());
    }

    @Override public ResponseEntity<Response<Page>> logs(String id,String kind,String operation,Boolean passed,Boolean test,
                                                         String type,String key,long before,int limit,int days) {
        return result(page(logs.calls(actor(),id,kind,operation,passed,test,type,key,before,limit,days)));
    }

    @Override public ResponseEntity<Response<Trace>> trace(String id,String type,String key,long before,int limit) {
        var trace = logs.trace(actor(),id,type,key,before,limit);
        var t = trace.snapshot().team();
        var team = t == null ? null : new Team(t.teamId(),t.status(),t.targetCount(),t.completeCount(),
                t.lockCount(),t.virtualCompleted(),t.createdAt(),t.changedAt(),t.deadline());
        var orders = trace.snapshot().orders().stream().map(o -> new Order(o.outTradeNo(),o.orderId(),o.status(),
                o.createdAt(),o.paidAt(),o.refundAt())).toList();
        var tasks = trace.snapshot().tasks().stream().map(s -> new Task(s.eventId(),s.taskType(),s.status(),
                s.attempts(),s.createdAt(),s.changedAt(),s.nextAt())).toList();
        return result(new Trace(team,orders,tasks,trace.snapshot().truncated(),page(trace.calls())));
    }

    private Target targetView(DeveloperTools.State state) {
        return new Target(state.testConfigured(),state.testApproved(),state.testUrl());
    }

    private Page page(DeveloperTools.Page p) {
        return new Page(p.items().stream().map(e -> new Entry(Long.toString(e.id()),e.kind(),e.operation(),e.requestId(),e.relatedId(),
                e.testMode(),e.succeeded(),e.code(),e.httpStatus(),e.elapsedMs(),e.attempt(),e.outTradeNo(),
                e.orderId(),e.teamId(),e.eventId(),e.createdAt())).toList(),p.nextBefore());
    }

    private <T> ResponseEntity<Response<T>> result(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
