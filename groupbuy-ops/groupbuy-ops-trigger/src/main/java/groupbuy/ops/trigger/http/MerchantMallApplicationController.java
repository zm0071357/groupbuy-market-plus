package groupbuy.ops.trigger.http;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationActorVO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.ProgressResponseDTO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.ResubmitRequestDTO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.SubmitRequestDTO;
import groupbuy.ops.api.mall.onboarding.MerchantMallApplicationApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.onboarding.IMallOnboardingCaseService;
import groupbuy.ops.trigger.http.security.MerchantServiceInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static groupbuy.ops.trigger.http.MallApplicationDtoAssembler.details;
import static groupbuy.ops.trigger.http.MallApplicationDtoAssembler.progress;

/** 将可信商家后端的入驻请求转交给运营用例。 */
@RestController
public class MerchantMallApplicationController implements MerchantMallApplicationApi {
    @Resource private IMallOnboardingCaseService onboarding;

    @Override
    public Response<ProgressResponseDTO> submit(String key, SubmitRequestDTO request) {
        return Response.success(progress(onboarding.submit(applicant(), key, details(request))));
    }

    @Override
    public Response<List<ProgressResponseDTO>> list(long afterId, int limit) {
        return Response.success(onboarding.applicantList(applicant(), afterId, limit)
                .stream().map(MallApplicationDtoAssembler::progress).toList());
    }

    @Override
    public Response<ProgressResponseDTO> detail(long id) {
        return Response.success(progress(onboarding.applicantDetail(applicant(), id)));
    }

    @Override
    public Response<ProgressResponseDTO> resubmit(long id, ResubmitRequestDTO request) {
        return Response.success(progress(onboarding.resubmit(applicant(), id,
                request.version(), details(request))));
    }


    private MallApplicationActorVO applicant() {
        return MallApplicationActorVO.legacyMerchant(MerchantServiceInterceptor.requireApplicant());
    }
}
