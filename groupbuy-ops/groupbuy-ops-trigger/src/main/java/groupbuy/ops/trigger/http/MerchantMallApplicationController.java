package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.MallApplicationDTO.Progress;
import groupbuy.ops.api.dto.MallApplicationDTO.Resubmit;
import groupbuy.ops.api.dto.MallApplicationDTO.Submit;
import groupbuy.ops.api.dto.MallApplicationDTO.UpdateCallback;
import groupbuy.ops.api.mall.MerchantMallApplicationApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.MallOnboardingCase;
import groupbuy.ops.trigger.http.security.MerchantServiceInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static groupbuy.ops.trigger.http.MallApplicationDtoAssembler.details;
import static groupbuy.ops.trigger.http.MallApplicationDtoAssembler.progress;

/** 将可信商家后端的入驻请求转交给运营用例。 */
@RestController
public class MerchantMallApplicationController implements MerchantMallApplicationApi {
    @Resource private MallOnboardingCase onboarding;

    @Override
    public Response<Progress> submit(String key, Submit request) {
        return Response.success(progress(onboarding.submit(MerchantServiceInterceptor.requireApplicant(), key, details(request))));
    }

    @Override
    public Response<List<Progress>> list(long afterId, int limit) {
        return Response.success(onboarding.applicantList(MerchantServiceInterceptor.requireApplicant(), afterId, limit)
                .stream().map(MallApplicationDtoAssembler::progress).toList());
    }

    @Override
    public Response<Progress> detail(long id) {
        return Response.success(progress(onboarding.applicantDetail(MerchantServiceInterceptor.requireApplicant(), id)));
    }

    @Override
    public Response<Progress> resubmit(long id, Resubmit request) {
        return Response.success(progress(onboarding.resubmit(MerchantServiceInterceptor.requireApplicant(), id,
                request.version(), details(request))));
    }

    @Override
    public Response<Progress> callback(long id, UpdateCallback request) {
        return Response.success(progress(onboarding.updateCallback(MerchantServiceInterceptor.requireApplicant(), id,
                request.version(), request.callbackUrl())));
    }
}
