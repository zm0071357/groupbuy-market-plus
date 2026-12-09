package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.MallApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.ChangeRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.CommissionRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.CredentialResponseDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.RejectRequestDTO;
import groupbuy.ops.api.mall.OpsMallApplicationApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.MallOnboardingCaseService;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static groupbuy.ops.trigger.http.MallApplicationDtoAssembler.opsApplication;

/** 接收运营人员的入驻审核、联调与开通请求。 */
@RestController
public class OpsMallApplicationController implements OpsMallApplicationApi {
    @Resource private MallOnboardingCaseService onboarding;

    @Override
    public Response<List<ApplicationResponseDTO>> list(String status, long afterId, int limit) {
        return Response.success(onboarding.opsList(OpsSessionInterceptor.requireIdentity(), status, afterId, limit)
                .stream().map(MallApplicationDtoAssembler::opsApplication).toList());
    }

    @Override
    public Response<ApplicationResponseDTO> detail(long id) {
        return Response.success(opsApplication(onboarding.opsDetail(OpsSessionInterceptor.requireIdentity(), id)));
    }

    @Override
    public Response<ApplicationResponseDTO> approve(long id, ChangeRequestDTO request) {
        return Response.success(opsApplication(onboarding.approve(OpsSessionInterceptor.requireIdentity(), id, request.version())));
    }

    @Override
    public Response<ApplicationResponseDTO> reject(long id, RejectRequestDTO request) {
        return Response.success(opsApplication(onboarding.reject(OpsSessionInterceptor.requireIdentity(), id, request.version(), request.reason())));
    }

    @Override
    public Response<ApplicationResponseDTO> commission(long id, CommissionRequestDTO request) {
        return Response.success(opsApplication(onboarding.commission(OpsSessionInterceptor.requireIdentity(), id,
                request.version(), request.passed(), request.note())));
    }

    @Override
    public ResponseEntity<Response<CredentialResponseDTO>> open(long id, ChangeRequestDTO request) {
        var credential = onboarding.open(OpsSessionInterceptor.requireIdentity(), id, request.version());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new CredentialResponseDTO(credential.mallId(), credential.token())));
    }
}
