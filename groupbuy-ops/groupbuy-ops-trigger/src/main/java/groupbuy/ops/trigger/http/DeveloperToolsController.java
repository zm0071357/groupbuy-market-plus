package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.integration.DeveloperToolsApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.integration.DeveloperIntegrationCase;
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

    private long actor() { return MerchantSessionInterceptor.requireIdentity().requireMallApplicantId(); }

    @Override public ResponseEntity<Response<Readiness>> readiness(String id) {
        var status = integration.readiness(actor(),id);
        return result(new Readiness(status.signingReady(),status.testConfigured(),status.testApproved(),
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

    private Target targetView(DeveloperTools.State state) {
        return new Target(state.testConfigured(),state.testApproved(),state.testUrl());
    }

    private <T> ResponseEntity<Response<T>> result(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
