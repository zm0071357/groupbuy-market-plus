package groupbuy.ops.trigger.http;

import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ResubmitRequestDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.SubmitRequestDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.shop.onboarding.MallShopApplicationApi;
import groupbuy.ops.cases.shop.onboarding.IShopOnboardingCaseService;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationDetailsVO;
import groupbuy.ops.trigger.http.security.ShopIntakeServiceInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RestController;

import static groupbuy.ops.trigger.http.ShopApplicationDtoAssembler.application;

/** 在核心服务鉴权通过后接收商城托管的商铺入驻操作。 */
@RestController
public class MallShopApplicationController implements MallShopApplicationApi {
    @Resource private IShopOnboardingCaseService onboarding;

    @Override
    public Response<ApplicationResponseDTO> submit(String key, SubmitRequestDTO request) {
        return Response.success(application(onboarding.submit(ShopIntakeServiceInterceptor.requireMallId(), key,
                request.externalShopId(), ShopApplicationDetailsVO.from(request.shopName(), request.phone(), request.email()))));
    }

    @Override
    public Response<ApplicationResponseDTO> detail(long id) {
        return Response.success(application(onboarding.mallDetail(ShopIntakeServiceInterceptor.requireMallId(), id)));
    }

    @Override
    public Response<ApplicationResponseDTO> resubmit(long id, ResubmitRequestDTO request) {
        return Response.success(application(onboarding.resubmit(ShopIntakeServiceInterceptor.requireMallId(), id,
                request.version(), ShopApplicationDetailsVO.from(request.shopName(), request.phone(), request.email()))));
    }
}
