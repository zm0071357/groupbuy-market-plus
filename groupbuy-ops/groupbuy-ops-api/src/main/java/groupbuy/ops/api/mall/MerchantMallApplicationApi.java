package groupbuy.ops.api.mall;

import groupbuy.ops.api.dto.MallApplicationDTO.Progress;
import groupbuy.ops.api.dto.MallApplicationDTO.Resubmit;
import groupbuy.ops.api.dto.MallApplicationDTO.Submit;
import groupbuy.ops.api.dto.MallApplicationDTO.UpdateCallback;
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
    Response<Progress> submit(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                              @Valid @RequestBody Submit request);

    /** 分页查询本人申请，按编号升序返回。 */
    @GetMapping
    Response<List<Progress>> list(@RequestParam(value = "afterId", defaultValue = "0") long afterId,
                                  @RequestParam(value = "limit", defaultValue = "20") int limit);

    /** 查询本人申请的资料及进度。 */
    @GetMapping("/{id}")
    Response<Progress> detail(@PathVariable("id") long id);

    /** 原申请被驳回后沿用原编号补交。 */
    @PostMapping("/{id}/resubmit")
    Response<Progress> resubmit(@PathVariable("id") long id, @Valid @RequestBody Resubmit request);

    /** 修改本人尚未冻结的待开通申请的回调地址。 */
    @PutMapping("/{id}/callback")
    Response<Progress> callback(@PathVariable("id") long id, @Valid @RequestBody UpdateCallback request);
}
