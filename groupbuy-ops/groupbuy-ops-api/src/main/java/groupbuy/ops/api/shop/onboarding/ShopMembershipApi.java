package groupbuy.ops.api.shop.onboarding;

import groupbuy.ops.api.shop.onboarding.dto.ShopMembershipDTO.AcceptShopRequestDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopMembershipDTO.ShopResponseDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopMembershipDTO.ShopsResponseDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 商家普通会话下的商铺查询和授权确认接口。 */
@RequestMapping(ShopMembershipApi.BASE)
public interface ShopMembershipApi {

    String BASE = "/merchant/api/v1/shops";

    /** 读取本人已授权且所在商城仍启用的商铺。 */
    @GetMapping
    ResponseEntity<Response<ShopsResponseDTO>> listActive(
            @RequestParam(name = "after", defaultValue = "0") @PositiveOrZero long after);

    /** 读取本人仍待确认且所在商城启用的商铺。 */
    @GetMapping("/pending")
    ResponseEntity<Response<ShopsResponseDTO>> listPending(
            @RequestParam(name = "after", defaultValue = "0") @PositiveOrZero long after);

    /** 校验当前授权并获取该商铺。 */
    @GetMapping("/{shopAccountId}")
    ResponseEntity<Response<ShopResponseDTO>> detail(@PathVariable("shopAccountId") @Positive long shopAccountId);

    /** 使用本人邮箱校验凭证确认一项待办商铺授权。 */
    @PostMapping("/{shopAccountId}/accept")
    ResponseEntity<Response<ShopResponseDTO>> accept(@PathVariable("shopAccountId") @Positive long shopAccountId,
            @Valid @RequestBody AcceptShopRequestDTO request);
}
