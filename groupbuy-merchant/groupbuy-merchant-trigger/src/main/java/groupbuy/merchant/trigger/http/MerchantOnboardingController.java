package groupbuy.merchant.trigger.http;

import groupbuy.merchant.api.onboarding.MerchantOnboardingDTO.ApplicationRequestDTO;
import groupbuy.merchant.api.onboarding.MerchantOnboardingDTO.ApplicationResponseDTO;
import groupbuy.merchant.api.onboarding.MerchantOnboardingDTO.CallbackRequestDTO;
import groupbuy.merchant.api.onboarding.MerchantOnboardingDTO.ResubmitRequestDTO;
import groupbuy.merchant.api.response.Response;
import groupbuy.merchant.cases.onboarding.MerchantOnboardingCase;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationProgressVO;
import groupbuy.merchant.trigger.http.security.MerchantSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 商城开发者办理本人入驻申请的 HTTP 入口。 */
@RestController
@RequestMapping("/merchant/api/v1/onboarding/applications")
public class MerchantOnboardingController {

    @Resource
    private MerchantOnboardingCase onboarding;

    /** 首次提交资料，重试时携带同一个页面提交标识。 */
    @PostMapping
    public Response<ApplicationResponseDTO> submit(@RequestHeader(name = "X-Submission-Id", required = false) String submissionId,
                                                    @RequestBody ApplicationRequestDTO request) {
        return Response.success(response(onboarding.submit(applicantId(), submissionId, details(request))));
    }

    /** 分页查看本人申请。 */
    @GetMapping
    public Response<List<ApplicationResponseDTO>> list(@RequestParam(name = "afterId", defaultValue = "0") long afterId,
                                                       @RequestParam(name = "limit", defaultValue = "20") int limit) {
        return Response.success(onboarding.list(applicantId(), afterId, limit).stream().map(this::response).toList());
    }

    /** 查询本人申请详情。 */
    @GetMapping("/{id}")
    public Response<ApplicationResponseDTO> detail(@PathVariable("id") long id) {
        return Response.success(response(onboarding.detail(applicantId(), id)));
    }

    /** 驳回后沿用原申请编号补交资料。 */
    @PostMapping("/{id}/resubmit")
    public Response<ApplicationResponseDTO> resubmit(@PathVariable("id") long id, @RequestBody ResubmitRequestDTO request) {
        var details = new ApplicationDetailsVO(request.name(), request.callbackUrl(), request.contactName(), request.contactInfo());
        return Response.success(response(onboarding.resubmit(applicantId(), id, request.version(), details)));
    }

    /** 修改本人待开通申请的回调地址。 */
    @PutMapping("/{id}/callback")
    public Response<ApplicationResponseDTO> updateCallback(@PathVariable("id") long id, @RequestBody CallbackRequestDTO request) {
        return Response.success(response(onboarding.updateCallback(applicantId(), id, request.version(), request.callbackUrl())));
    }

    private long applicantId() {
        return MerchantSessionInterceptor.requireMallDeveloper().accountId();
    }

    private ApplicationDetailsVO details(ApplicationRequestDTO request) {
        return new ApplicationDetailsVO(request.name(), request.callbackUrl(), request.contactName(), request.contactInfo());
    }

    private ApplicationResponseDTO response(ApplicationProgressVO row) {
        return new ApplicationResponseDTO(row.id(), row.mallId(), row.name(), row.callbackUrl(), row.contactName(),
                row.contactInfo(), row.status(), row.rejectionReason(), row.openingPending(), row.createdAt(),
                row.updatedAt(), row.version());
    }
}
