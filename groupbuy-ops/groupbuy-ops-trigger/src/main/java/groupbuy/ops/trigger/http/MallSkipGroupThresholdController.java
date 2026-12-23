package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.integration.MallSkipGroupThresholdApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.integration.MallSkipGroupThresholdCase;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.domain.mall.integration.model.valobj.MallSkipGroupThresholdVO;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopWorkspaceTokens;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Function;

/** 核验商城运营授权后，按会话归属读取或保存免拼设置。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class MallSkipGroupThresholdController implements MallSkipGroupThresholdApi {
    private final MallSkipGroupThresholdCase thresholds;
    private final MallOperationsSsoCaseService mallSessions;
    private final HttpServletRequest request;

    public MallSkipGroupThresholdController(MallSkipGroupThresholdCase thresholds,
            MallOperationsSsoCaseService mallSessions, HttpServletRequest request) {
        this.thresholds = thresholds;
        this.mallSessions = mallSessions;
        this.request = request;
    }

    @Override
    public ResponseEntity<Response<ThresholdResponseDTO>> get() {
        return inMallOperationsWorkspace(thresholds::get);
    }

    @Override
    public ResponseEntity<Response<ThresholdResponseDTO>> save(ThresholdRequestDTO threshold) {
        return inMallOperationsWorkspace(session -> thresholds.save(session, threshold.enabled(), threshold.requiredOrders()));
    }

    private ResponseEntity<Response<ThresholdResponseDTO>> inMallOperationsWorkspace(
            Function<MallOperationsSession, MallSkipGroupThresholdVO> operation) {
        String token = ShopWorkspaceTokens.require(request);
        MallOperationsSession session = mallSessions.authorize(token);
        MallSkipGroupThresholdVO threshold = operation.apply(session);
        if ("interactive".equals(request.getHeader("X-Workspace-Activity"))) {
            mallSessions.recordActivity(token);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new ThresholdResponseDTO(threshold.enabled(), threshold.requiredOrders())));
    }
}
