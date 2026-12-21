package groupbuy.market.plus.trigger.http;

import com.fasterxml.jackson.databind.JsonNode;
import groupbuy.market.plus.api.dto.ShopSsoLaunchDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.mall.model.valobj.ShopSsoLaunchVO;
import groupbuy.market.plus.domain.mall.service.ShopSsoLaunchService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static groupbuy.market.plus.trigger.http.MallAccessAuthConfig.MALL_ID_ATTRIBUTE;

/** 处理商城服务端发起的工作区单点登录。 */
@RestController
public class ShopSsoLaunchController {
    private final ShopSsoLaunchService service;

    public ShopSsoLaunchController(ShopSsoLaunchService service) {
        this.service = service;
    }

    /** 使用商城鉴权结果确定请求归属。 */
    @PostMapping("/open/v1/group-buy/shop-sso/launches")
    public ResponseEntity<Response<ShopSsoLaunchDTO.Launch>> launch(
            @RequestAttribute(MALL_ID_ATTRIBUTE) String mallId, @RequestBody JsonNode body) {
        String scope = text(body, "scope");
        if (body.hasNonNull("scope") && scope == null) {
            return invalid();
        }
        var request = new ShopSsoLaunchDTO.Request(text(body, "externalShopId"),
                text(body, "operatorId"), text(body, "mallSessionId"), scope);
        boolean validScope = scope == null || "SHOP".equals(scope) || "MALL_OPERATIONS".equals(scope);
        boolean validExternalShop = "MALL_OPERATIONS".equals(scope)
                ? !body.hasNonNull("externalShopId") : validIdentifier(request.externalShopId());
        if (!validScope || !validExternalShop || !validIdentifier(request.operatorId())
                || !validIdentifier(request.mallSessionId())) {
            return invalid();
        }
        return response(service.launch(mallId, new ShopSsoLaunchVO.Request(
                request.externalShopId(), request.operatorId(), request.mallSessionId(), request.scope())));
    }

    /** 保持参数错误也返回开放接口响应结构。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Response<ShopSsoLaunchDTO.Launch>> invalid() {
        return response(new ShopSsoLaunchVO.Result(400, "SHOP_SSO_INVALID_REQUEST", "请核对工作区授权请求参数", null));
    }

    private static String text(JsonNode body, String field) {
        return body.path(field).textValue();
    }

    private static boolean validIdentifier(String value) {
        return value != null && !value.isBlank()
                && value.codePoints().noneMatch(Character::isISOControl);
    }

    private static ResponseEntity<Response<ShopSsoLaunchDTO.Launch>> response(ShopSsoLaunchVO.Result result) {
        var launch = result.launch();
        var data = launch == null ? null : new ShopSsoLaunchDTO.Launch(launch.launchUrl(), launch.expiresInSeconds());
        return ResponseEntity.status(result.status()).cacheControl(CacheControl.noStore())
                .body(Response.<ShopSsoLaunchDTO.Launch>builder().code(result.code()).info(result.info()).data(data).build());
    }
}
