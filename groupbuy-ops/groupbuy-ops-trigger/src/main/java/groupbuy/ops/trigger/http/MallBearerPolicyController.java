package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.integration.MallBearerPolicyApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.integration.MallBearerPolicyCase;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 由已登录的商城开发者查询和修改全局 Bearer 设置。 */
@MerchantFeatureComponent
@MerchantApiEndpoint
@RestController
public class MallBearerPolicyController implements MallBearerPolicyApi {
    private final MallBearerPolicyCase policy;

    public MallBearerPolicyController(MallBearerPolicyCase policy) {
        this.policy = policy;
    }

    @Override
    public ResponseEntity<Response<PolicyView>> get(String mallId) {
        return response(policy.get(actor(), mallId));
    }

    @Override
    public ResponseEntity<Response<PolicyView>> save(String mallId, PolicyRequest request) {
        return response(policy.save(actor(), mallId, request.globalEnabled()));
    }

    private static long actor() {
        return MerchantSessionInterceptor.requireIdentity().requireMallApplicantId();
    }

    private static ResponseEntity<Response<PolicyView>> response(boolean enabled) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(new PolicyView(enabled)));
    }
}
