package groupbuy.ops.trigger.http;

import groupbuy.ops.api.shop.onboarding.dto.ShopMembershipDTO.AcceptShopRequestDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopMembershipDTO.ShopResponseDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopMembershipDTO.ShopsResponseDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.shop.onboarding.ShopMembershipApi;
import groupbuy.ops.cases.shop.onboarding.IShopMembershipCaseService;
import groupbuy.ops.domain.shop.onboarding.model.valobj.AuthorizedShopVO;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 将当前普通会话关联的账号作为商铺授权查询和确认的调用人。 */
@MerchantApiEndpoint
@MerchantFeatureComponent
@RestController
public class ShopMembershipController implements ShopMembershipApi {

    @Resource
    private IShopMembershipCaseService shops;

    @Override
    public ResponseEntity<Response<ShopsResponseDTO>> listActive(long after) {
        return response(page(shops.listActive(MerchantSessionInterceptor.requireIdentity(), after)));
    }

    @Override
    public ResponseEntity<Response<ShopsResponseDTO>> listPending(long after) {
        return response(page(shops.listPending(MerchantSessionInterceptor.requireIdentity(), after)));
    }

    @Override
    public ResponseEntity<Response<ShopResponseDTO>> detail(long shopAccountId) {
        return response(shop(shops.requireActiveShop(MerchantSessionInterceptor.requireIdentity(), shopAccountId)));
    }

    @Override
    public ResponseEntity<Response<ShopResponseDTO>> accept(long shopAccountId, AcceptShopRequestDTO request) {
        return response(shop(shops.accept(MerchantSessionInterceptor.requireIdentity(), shopAccountId,
                request.shopAccessToken())));
    }

    private static ShopsResponseDTO page(IShopMembershipCaseService.Page page) {
        return new ShopsResponseDTO(page.items().stream().map(ShopMembershipController::shop).toList(),
                page.nextAfter() == null ? null : page.nextAfter().toString());
    }

    private static ShopResponseDTO shop(AuthorizedShopVO shop) {
        return new ShopResponseDTO(Long.toString(shop.shopAccountId()), shop.mallId(), shop.externalShopId(), shop.shopName());
    }

    private static <T> ResponseEntity<Response<T>> response(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
