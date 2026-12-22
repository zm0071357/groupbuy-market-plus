package groupbuy.ops.api.mall.onboarding;

import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.ChangeRequestDTO;
import groupbuy.ops.api.mall.onboarding.dto.MallApplicationDTO.RejectRequestDTO;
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

/** 运营人员处理商城申请的 HTTP 接口。 */
@RequestMapping(OpsMallApplicationApi.BASE)
public interface OpsMallApplicationApi {
    String BASE = OpsAuthApi.API_BASE + "/onboarding/applications";

    /** 按指定状态和编号分页，省略状态时查询全部。 */
    @GetMapping
    Response<List<ApplicationResponseDTO>> list(
            @RequestParam(value = "status", required = false) String status,
            @PositiveOrZero @RequestParam(value = "afterId", defaultValue = "0") long afterId,
            @Min(1) @Max(100) @RequestParam(value = "limit", defaultValue = "20") int limit);

    /** 查询指定申请的完整资料及审核进度。 */
    @GetMapping("/{id}")
    Response<ApplicationResponseDTO> detail(@Positive @PathVariable("id") long id);

    /** 审核通过并登记商城，登记结果未知时沿原申请及当前版本重试。 */
    @PostMapping("/{id}/approve")
    Response<ApplicationResponseDTO> approve(
            @Positive @PathVariable("id") long id,
            @Valid @RequestBody ChangeRequestDTO request);

    /** 审核驳回并记录可公开原因。 */
    @PostMapping("/{id}/reject")
    Response<ApplicationResponseDTO> reject(
            @Positive @PathVariable("id") long id,
            @Valid @RequestBody RejectRequestDTO request);

}
