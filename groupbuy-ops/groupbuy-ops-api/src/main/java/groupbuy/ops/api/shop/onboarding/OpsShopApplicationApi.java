package groupbuy.ops.api.shop.onboarding;

import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.ApproveRequestDTO;
import groupbuy.ops.api.shop.onboarding.dto.ShopApplicationDTO.RejectRequestDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.account.ops.OpsAuthApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** 团一团运营人员查看及审核商铺入驻申请的接口。 */
@RequestMapping(OpsShopApplicationApi.BASE)
public interface OpsShopApplicationApi {
    String BASE = OpsAuthApi.API_BASE + "/shop-onboarding/applications";

    /** 按申请编号升序分页，省略状态时查询全部状态。 */
    @GetMapping
    Response<List<ApplicationResponseDTO>> list(
            @RequestParam(value = "status", required = false) String status,
            @PositiveOrZero @RequestParam(value = "afterId", defaultValue = "0") long afterId,
            @Min(1) @Max(100) @RequestParam(value = "limit", defaultValue = "30") int limit);

    /** 查询申请的完整资料、审核状态及开户编号。 */
    @GetMapping("/{id}")
    Response<ApplicationResponseDTO> detail(@Positive @PathVariable("id") long id);

    /** 对当前待审核版本开户，并返回开户结果。 */
    @PostMapping("/{id}/approve")
    Response<ApplicationResponseDTO> approve(@Positive @PathVariable("id") long id,
                                             @Valid @RequestBody ApproveRequestDTO request);

    /** 对当前待审核版本执行驳回，原因同步给所属商城。 */
    @PostMapping("/{id}/reject")
    Response<ApplicationResponseDTO> reject(@Positive @PathVariable("id") long id,
                                            @Valid @RequestBody RejectRequestDTO request);
}
