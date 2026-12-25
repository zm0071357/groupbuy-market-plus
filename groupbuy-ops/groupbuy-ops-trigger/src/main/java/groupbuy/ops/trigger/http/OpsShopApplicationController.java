package groupbuy.ops.trigger.http;

import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ApproveRequestDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.RejectRequestDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.shop.onboarding.OpsShopApplicationApi;
import groupbuy.ops.cases.shop.onboarding.IShopOnboardingCaseService;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static groupbuy.ops.trigger.http.ShopApplicationDtoAssembler.application;

/** 接收团一团运营人员的商铺申请查看和审核操作。 */
@RestController
public class OpsShopApplicationController implements OpsShopApplicationApi {
    @Resource private IShopOnboardingCaseService onboarding;

    @Override
    public Response<List<ApplicationResponseDTO>> list(String status, long afterId, int limit) {
        return Response.success(onboarding.opsList(OpsSessionInterceptor.requireExternalIdentity(), status, afterId, limit)
                .stream().map(ShopApplicationDtoAssembler::application).toList());
    }

    @Override
    public Response<ApplicationResponseDTO> detail(long id) {
        return Response.success(application(onboarding.opsDetail(OpsSessionInterceptor.requireExternalIdentity(), id)));
    }

    @Override
    public Response<ApplicationResponseDTO> approve(long id, ApproveRequestDTO request) {
        return Response.success(application(onboarding.approve(OpsSessionInterceptor.requireExternalIdentity(), id, request.version())));
    }

    @Override
    public Response<ApplicationResponseDTO> reject(long id, RejectRequestDTO request) {
        return Response.success(application(onboarding.reject(OpsSessionInterceptor.requireExternalIdentity(), id,
                request.version(), request.reason())));
    }
}
