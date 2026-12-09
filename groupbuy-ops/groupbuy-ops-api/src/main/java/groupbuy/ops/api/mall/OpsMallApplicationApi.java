package groupbuy.ops.api.mall;

import groupbuy.ops.api.dto.MallApplicationDTO.ApplicationResponseDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.ChangeRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.CommissionRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.CredentialResponseDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.RejectRequestDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.system.OpsAuthApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.http.ResponseEntity;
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

    /** 审核通过并分配商城编号。 */
    @PostMapping("/{id}/approve")
    Response<ApplicationResponseDTO> approve(
            @Positive @PathVariable("id") long id,
            @Valid @RequestBody ChangeRequestDTO request);

    /** 审核驳回并记录可公开原因。 */
    @PostMapping("/{id}/reject")
    Response<ApplicationResponseDTO> reject(
            @Positive @PathVariable("id") long id,
            @Valid @RequestBody RejectRequestDTO request);

    /** 记录当前地址对应的联调情况。 */
    @PostMapping("/{id}/commission")
    Response<ApplicationResponseDTO> commission(
            @Positive @PathVariable("id") long id,
            @Valid @RequestBody CommissionRequestDTO request);

    /** 超管正式开通或重试确认已有开通结果。 */
    @PostMapping("/{id}/open")
    ResponseEntity<Response<CredentialResponseDTO>> open(
            @Positive @PathVariable("id") long id,
            @Valid @RequestBody ChangeRequestDTO request);
}
