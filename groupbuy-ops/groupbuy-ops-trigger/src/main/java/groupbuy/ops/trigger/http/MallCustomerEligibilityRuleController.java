package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.integration.MallCustomerEligibilityRuleApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.integration.MallCustomerEligibilityRuleCase;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.domain.mall.integration.model.valobj.MallCustomerEligibilityRuleVO;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopWorkspaceTokens;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Function;

/** 实时核验商城运营会话后，按会话归属读取或保存老带新门槛。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class MallCustomerEligibilityRuleController implements MallCustomerEligibilityRuleApi {
    private final MallCustomerEligibilityRuleCase rules;
    private final MallOperationsSsoCaseService mallSessions;
    private final HttpServletRequest request;

    public MallCustomerEligibilityRuleController(MallCustomerEligibilityRuleCase rules,
            MallOperationsSsoCaseService mallSessions, HttpServletRequest request) {
        this.rules = rules;
        this.mallSessions = mallSessions;
        this.request = request;
    }

    @Override
    public ResponseEntity<Response<RuleResponseDTO>> get() {
        return inMallOperationsWorkspace(rules::get);
    }

    @Override
    public ResponseEntity<Response<RuleResponseDTO>> save(RuleRequestDTO rule) {
        return inMallOperationsWorkspace(session -> rules.save(session, rule.newCustomerDays(), rule.maxCompletedOrders()));
    }

    private ResponseEntity<Response<RuleResponseDTO>> inMallOperationsWorkspace(
            Function<MallOperationsSession, MallCustomerEligibilityRuleVO> operation) {
        String token = ShopWorkspaceTokens.require(request);
        MallOperationsSession session = mallSessions.authorize(token);
        MallCustomerEligibilityRuleVO rule = operation.apply(session);
        if ("interactive".equals(request.getHeader("X-Workspace-Activity"))) {
            mallSessions.recordActivity(token);
        }
        return response(rule);
    }

    private static ResponseEntity<Response<RuleResponseDTO>> response(MallCustomerEligibilityRuleVO rule) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new RuleResponseDTO(rule.newCustomerDays(), rule.maxCompletedOrders())));
    }
}
