package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.integration.MallSdkConfigurationApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.integration.MallSdkConfigurationCase;
import groupbuy.ops.domain.mall.integration.model.valobj.StandardEndpointPlan;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import java.util.LinkedHashMap;
import java.util.Map;

/** 从开发者会话获取操作者，禁止预览请求携带凭证。 */
@MerchantFeatureComponent
@MerchantApiEndpoint
@RestController
public class MallSdkConfigurationController implements MallSdkConfigurationApi {
    private final MallSdkConfigurationCase service;
    public MallSdkConfigurationController(MallSdkConfigurationCase service) { this.service = service; }

    @Override public ResponseEntity<Response<Snapshot>> get(String id) {
        return result(service.snapshot(actor(),id));
    }

    @Override public ResponseEntity<Response<Snapshot>> preview(String id, Request input) {
        if (input.credentials() != null) throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
        return result(service.preview(actor(),id,draft(input)));
    }

    @Override public ResponseEntity<Response<Snapshot>> apply(String id, Request input) {
        return result(service.apply(actor(),id,draft(input),input.credentials() == null ? Map.of() : input.credentials()));
    }

    private long actor() { return MerchantSessionInterceptor.requireIdentity().requireMallApplicantId(); }

    private StandardEndpointPlan.Draft draft(Request input) {
        var changes = new LinkedHashMap<String,StandardEndpointPlan.Change>();
        input.endpoints().forEach((name,item) -> changes.put(name,
                new StandardEndpointPlan.Change(item.bearerEnabled(),item.credentialAction())));
        return new StandardEndpointPlan.Draft(input.version(),input.revision(),input.baseUrl(),
                input.includeCustomer(),input.enableGlobalBearer(),Map.copyOf(changes));
    }

    private ResponseEntity<Response<Snapshot>> result(StandardEndpointPlan.View view) {
        var items = view.items().stream().map(i -> new EndpointView(i.endpoint(),i.currentUrl(),i.proposedUrl(),
                i.bearerEnabled(),i.credentialConfigured(),i.allowed(),i.effectiveBearer(),i.credentialAction(),i.issues())).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(new Snapshot(
                view.revision(),view.globalEnabled(),items,view.canApply(),view.suggestedCallbackUrl(),view.template())));
    }
}
