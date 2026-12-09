package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.MallApplicationDTO.Application;
import groupbuy.ops.api.dto.MallApplicationDTO.Change;
import groupbuy.ops.api.dto.MallApplicationDTO.Commission;
import groupbuy.ops.api.dto.MallApplicationDTO.CredentialResponse;
import groupbuy.ops.api.dto.MallApplicationDTO.Reject;
import groupbuy.ops.api.mall.OpsMallApplicationApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.MallOnboardingCase;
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
    @Resource private MallOnboardingCase onboarding;

    @Override
    public Response<List<Application>> list(String status, long afterId, int limit) {
        return Response.success(onboarding.opsList(OpsSessionInterceptor.requireIdentity(), status, afterId, limit)
                .stream().map(MallApplicationDtoAssembler::opsApplication).toList());
    }

    @Override
    public Response<Application> detail(long id) {
        return Response.success(opsApplication(onboarding.opsDetail(OpsSessionInterceptor.requireIdentity(), id)));
    }

    @Override
    public Response<Application> approve(long id, Change request) {
        return Response.success(opsApplication(onboarding.approve(OpsSessionInterceptor.requireIdentity(), id, request.version())));
    }

    @Override
    public Response<Application> reject(long id, Reject request) {
        return Response.success(opsApplication(onboarding.reject(OpsSessionInterceptor.requireIdentity(), id, request.version(), request.reason())));
    }

    @Override
    public Response<Application> commission(long id, Commission request) {
        return Response.success(opsApplication(onboarding.commission(OpsSessionInterceptor.requireIdentity(), id,
                request.version(), request.passed(), request.note())));
    }

    @Override
    public ResponseEntity<Response<CredentialResponse>> open(long id, Change request) {
        var credential = onboarding.open(OpsSessionInterceptor.requireIdentity(), id, request.version());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new CredentialResponse(credential.mallId(), credential.token())));
    }
}
