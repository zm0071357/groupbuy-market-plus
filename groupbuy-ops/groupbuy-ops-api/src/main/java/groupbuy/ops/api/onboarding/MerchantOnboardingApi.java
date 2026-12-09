package groupbuy.ops.api.onboarding;

import groupbuy.ops.api.dto.MerchantOnboardingDTO.ApplicationRequestDTO;
import groupbuy.ops.api.dto.MerchantOnboardingDTO.ApplicationResponseDTO;
import groupbuy.ops.api.dto.MerchantOnboardingDTO.CallbackRequestDTO;
import groupbuy.ops.api.dto.MerchantOnboardingDTO.ResubmitRequestDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** 商城开发者办理本人入驻申请的 HTTP 契约。 */
@RequestMapping(MerchantOnboardingApi.BASE)
public interface MerchantOnboardingApi {

    String ONBOARDING_BASE = "/merchant/api/v1/onboarding";
    String BASE = ONBOARDING_BASE + "/applications";

    /** 首次提交资料，重试时携带同一个页面提交标识。 */
    @PostMapping
    Response<ApplicationResponseDTO> submit(@RequestHeader(name = "X-Submission-Id", required = false) String submissionId,
            @Valid @RequestBody ApplicationRequestDTO request, BindingResult validation);

    /** 按申请编号升序分页查看本人申请，单页最多 100 条。 */
    @GetMapping
    Response<List<ApplicationResponseDTO>> list(
            @PositiveOrZero(message = "分页参数不正确")
            @RequestParam(name = "afterId", defaultValue = "0") long afterId,
            @Min(value = 1, message = "分页参数不正确") @Max(value = 100, message = "分页参数不正确")
            @RequestParam(name = "limit", defaultValue = "20") int limit);

    /** 查询本人申请详情。 */
    @GetMapping("/{id}")
    Response<ApplicationResponseDTO> detail(@Positive(message = "申请编号不正确") @PathVariable("id") long id);

    /** 驳回后沿用原申请编号和当前版本补交资料。 */
    @PostMapping("/{id}/resubmit")
    Response<ApplicationResponseDTO> resubmit(
            @Positive(message = "申请编号不正确") @PathVariable("id") long id,
            @Valid @RequestBody ResubmitRequestDTO request,
            BindingResult validation);

    /** 按当前版本修改本人待开通申请的回调地址。 */
    @PutMapping("/{id}/callback")
    Response<ApplicationResponseDTO> updateCallback(
            @Positive(message = "申请编号不正确") @PathVariable("id") long id,
            @Valid @RequestBody CallbackRequestDTO request,
            BindingResult validation);
}
