package groupbuy.ops.api.shop.onboarding;

import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ResubmitRequestDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.SubmitRequestDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

/** 供拼团核心代表已认证的商城提交和查询商铺申请。 */
@RequestMapping(MallShopApplicationApi.BASE)
public interface MallShopApplicationApi {
    String BASE = "/internal/mall/v1/shop-onboarding/applications";

    /** 按商城和首次提交键幂等创建商铺申请。 */
    @PostMapping
    Response<ApplicationResponseDTO> submit(@RequestHeader(value = "Idempotency-Key", required = false) String key,
                                            @Valid @RequestBody SubmitRequestDTO request);

    /** 查询本商城下的申请及处理进度。 */
    @GetMapping("/{id}")
    Response<ApplicationResponseDTO> detail(@Positive @PathVariable("id") long id);

    /** 已驳回的本商城申请可用当前版本补交资料。 */
    @PostMapping("/{id}/resubmit")
    Response<ApplicationResponseDTO> resubmit(@Positive @PathVariable("id") long id,
                                              @Valid @RequestBody ResubmitRequestDTO request);
}
