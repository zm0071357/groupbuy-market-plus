package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.MallApplicationDTO.ProgressResponseDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.ResubmitRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.SubmitRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.UpdateCallbackRequestDTO;
import groupbuy.ops.api.mall.MerchantMallApplicationApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.MallOnboardingCaseService;
import groupbuy.ops.trigger.http.security.MerchantServiceInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static groupbuy.ops.trigger.http.MallApplicationDtoAssembler.details;
import static groupbuy.ops.trigger.http.MallApplicationDtoAssembler.progress;

/** 将可信商家后端的入驻请求转交给运营用例。 */
@RestController
public class MerchantMallApplicationController implements MerchantMallApplicationApi {
    @Resource private MallOnboardingCaseService onboarding;

    @Override
    public Response<ProgressResponseDTO> submit(String key, SubmitRequestDTO request) {
        return Response.success(progress(onboarding.submit(MerchantServiceInterceptor.requireApplicant(), key, details(request))));
    }

    @Override
    public Response<List<ProgressResponseDTO>> list(long afterId, int limit) {
        return Response.success(onboarding.applicantList(MerchantServiceInterceptor.requireApplicant(), afterId, limit)
                .stream().map(MallApplicationDtoAssembler::progress).toList());
    }

    @Override
    public Response<ProgressResponseDTO> detail(long id) {
        return Response.success(progress(onboarding.applicantDetail(MerchantServiceInterceptor.requireApplicant(), id)));
    }

    @Override
    public Response<ProgressResponseDTO> resubmit(long id, ResubmitRequestDTO request) {
        return Response.success(progress(onboarding.resubmit(MerchantServiceInterceptor.requireApplicant(), id,
                request.version(), details(request))));
    }

    @Override
    public Response<ProgressResponseDTO> callback(long id, UpdateCallbackRequestDTO request) {
        return Response.success(progress(onboarding.updateCallback(MerchantServiceInterceptor.requireApplicant(), id,
                request.version(), request.callbackUrl())));
    }
}
