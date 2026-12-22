package groupbuy.ops.api.shop.access;

import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.ExchangeRequestDTO;
import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.ExchangeResponseDTO;
import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.LaunchRequestDTO;
import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.LaunchResponseDTO;
import groupbuy.ops.api.shop.access.dto.ShopSsoDTO.OperationsExchangeResponseDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** 核心中转商城跳转请求，浏览器通过团一团同源接口兑换会话。 */
public interface ShopSsoApi {
    String INTERNAL_LAUNCH = "/internal/merchant/v1/shop-sso/launches";
    String WORKSPACE_EXCHANGE = "/workspace/api/v1/shop-sso/exchanges";
    String OPERATIONS_EXCHANGE = "/workspace/api/v1/mall-sso/exchanges";

    /** 为核心已验证的商城创建短时跳转。 */
    @PostMapping(INTERNAL_LAUNCH)
    ResponseEntity<Response<LaunchResponseDTO>> launch(@Valid @RequestBody LaunchRequestDTO request);

    /** 一次性消费商城运营跳转凭证并建立商城级会话。 */
    @PostMapping(OPERATIONS_EXCHANGE)
    ResponseEntity<Response<OperationsExchangeResponseDTO>> operationsExchange(@Valid @RequestBody ExchangeRequestDTO request);

    /** 一次性消费跳转凭证并建立单店会话。 */
    @PostMapping(WORKSPACE_EXCHANGE)
    ResponseEntity<Response<ExchangeResponseDTO>> exchange(@Valid @RequestBody ExchangeRequestDTO request);
}
