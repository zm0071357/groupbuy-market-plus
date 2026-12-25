package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.ChangeRequestDTO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.RejectRequestDTO;
import groupbuy.ops.api.mall.onboarding.OpsMallApplicationApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.onboarding.IMallOnboardingCaseService;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static groupbuy.ops.trigger.http.MallApplicationDtoAssembler.opsApplication;

/** 接收运营人员的入驻审核和登记请求。 */
@RestController
public class OpsMallApplicationController implements OpsMallApplicationApi {
    @Resource private IMallOnboardingCaseService onboarding;

    @Override
    public Response<List<ApplicationResponseDTO>> list(String status, long afterId, int limit) {
        return Response.success(onboarding.opsList(OpsSessionInterceptor.requireExternalIdentity(), status, afterId, limit)
                .stream().map(MallApplicationDtoAssembler::opsApplication).toList());
    }

    @Override
    public Response<ApplicationResponseDTO> detail(long id) {
        return Response.success(opsApplication(onboarding.opsDetail(OpsSessionInterceptor.requireExternalIdentity(), id)));
    }

    @Override
    public Response<ApplicationResponseDTO> approve(long id, ChangeRequestDTO request) {
        return Response.success(opsApplication(onboarding.approve(OpsSessionInterceptor.requireExternalIdentity(), id, request.version())));
    }

    @Override
    public Response<ApplicationResponseDTO> reject(long id, RejectRequestDTO request) {
        return Response.success(opsApplication(onboarding.reject(OpsSessionInterceptor.requireExternalIdentity(), id, request.version(), request.reason())));
    }

}
