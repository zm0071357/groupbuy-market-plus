package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.developer.OpsDeveloperMallRecoveryApi;
import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.*;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.developer.IOpsDeveloperMallRecoveryCaseService;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import static groupbuy.ops.trigger.http.DeveloperMallDtoAssembler.page;
import static groupbuy.ops.trigger.http.DeveloperMallDtoAssembler.response;

/** 从平台运营会话判断是否有权核验商城归属申诉。 */
@RestController
public class OpsDeveloperMallRecoveryController implements OpsDeveloperMallRecoveryApi {
    @Resource
    private IOpsDeveloperMallRecoveryCaseService malls;

    @Override
    public ResponseEntity<Response<PageResponseDTO<TransferResponseDTO>>> list(String status, long after, int limit) {
        return response(page(malls.recoveryRequests(OpsSessionInterceptor.requireExternalIdentity(), status, after, limit),
                DeveloperMallDtoAssembler::transfer));
    }

    @Override
    public ResponseEntity<Response<Void>> review(long id, RecoveryReviewRequestDTO request) {
        malls.reviewRecovery(OpsSessionInterceptor.requireExternalIdentity(), id, request.approved(), request.reason());
        return response(null);
    }
}
