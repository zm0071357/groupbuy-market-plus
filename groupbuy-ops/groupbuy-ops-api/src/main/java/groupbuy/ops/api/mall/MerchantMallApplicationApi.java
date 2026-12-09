package groupbuy.ops.api.mall;

import groupbuy.ops.api.dto.MallApplicationDTO.ProgressResponseDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.ResubmitRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.SubmitRequestDTO;
import groupbuy.ops.api.dto.MallApplicationDTO.UpdateCallbackRequestDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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
    Response<List<ProgressResponseDTO>> list(@RequestParam(value = "afterId", defaultValue = "0") long afterId,
                                  @RequestParam(value = "limit", defaultValue = "20") int limit);

    /** 查询本人申请的资料及进度。 */
    @GetMapping("/{id}")
    Response<ProgressResponseDTO> detail(@PathVariable("id") long id);

    /** 原申请被驳回后沿用原编号补交。 */
    @PostMapping("/{id}/resubmit")
    Response<ProgressResponseDTO> resubmit(@PathVariable("id") long id, @Valid @RequestBody ResubmitRequestDTO request);

    /** 修改本人尚未冻结的待开通申请的回调地址。 */
    @PutMapping("/{id}/callback")
    Response<ProgressResponseDTO> callback(@PathVariable("id") long id, @Valid @RequestBody UpdateCallbackRequestDTO request);
}
