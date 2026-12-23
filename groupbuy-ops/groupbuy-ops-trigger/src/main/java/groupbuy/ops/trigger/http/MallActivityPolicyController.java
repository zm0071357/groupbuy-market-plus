package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.management.MallActivityPolicyApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.management.MallActivityPolicyCase;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.domain.mall.management.model.valobj.MallActivityPolicy;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopWorkspaceTokens;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Function;

/** 实时验证商城运营授权，按会话归属读取或保存玩法和优惠策略设置。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class MallActivityPolicyController implements MallActivityPolicyApi {
    private final MallActivityPolicyCase policies;
    private final MallOperationsSsoCaseService mallSessions;
    private final HttpServletRequest request;

    public MallActivityPolicyController(MallActivityPolicyCase policies,
            MallOperationsSsoCaseService mallSessions, HttpServletRequest request) {
        this.policies = policies;
        this.mallSessions = mallSessions;
        this.request = request;
    }

    @Override
    public ResponseEntity<Response<PolicyResponseDTO>> get() {
        return inMallOperationsWorkspace(policies::get);
    }

    @Override
    public ResponseEntity<Response<PolicyResponseDTO>> save(PolicyRequestDTO policy) {
        return inMallOperationsWorkspace(session ->
                policies.save(session, policy.enabledPlayTypes(), policy.enabledDiscountStrategies()));
    }

    private ResponseEntity<Response<PolicyResponseDTO>> inMallOperationsWorkspace(
            Function<MallOperationsSession, MallActivityPolicy> operation) {
        String token = ShopWorkspaceTokens.require(request);
        MallOperationsSession session = mallSessions.authorize(token);
        MallActivityPolicy policy = operation.apply(session);
        if ("interactive".equals(request.getHeader("X-Workspace-Activity"))) {
            mallSessions.recordActivity(token);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new PolicyResponseDTO(policy.enabledPlayTypes(),
                        policy.enabledDiscountStrategies())));
    }
}
