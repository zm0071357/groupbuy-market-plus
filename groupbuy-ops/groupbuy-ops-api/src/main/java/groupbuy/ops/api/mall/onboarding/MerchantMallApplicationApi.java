package groupbuy.ops.api.mall.onboarding;

import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.ProgressResponseDTO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.ResubmitRequestDTO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.SubmitRequestDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** 供可信商家后端代表申请人调用的运营内网入驻接口。 */
@RequestMapping(MerchantMallApplicationApi.BASE)
public interface MerchantMallApplicationApi {
    String BASE = "/internal/merchant/v1/onboarding/applications";

    /** 使用首次提交的幂等键创建商城申请。 */
    @PostMapping
    Response<ProgressResponseDTO> submit(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SubmitRequestDTO request);

    /** 分页查询本人申请，按编号升序返回。 */
    @GetMapping
    Response<List<ProgressResponseDTO>> list(
            @PositiveOrZero @RequestParam(value = "afterId", defaultValue = "0") long afterId,
            @Min(1) @Max(100) @RequestParam(value = "limit", defaultValue = "20") int limit);

    /** 查询本人申请的资料及进度。 */
    @GetMapping("/{id}")
    Response<ProgressResponseDTO> detail(@Positive @PathVariable("id") long id);

    /** 原申请被驳回后沿用原编号补交。 */
    @PostMapping("/{id}/resubmit")
    Response<ProgressResponseDTO> resubmit(
            @Positive @PathVariable("id") long id,
            @Valid @RequestBody ResubmitRequestDTO request);

}
