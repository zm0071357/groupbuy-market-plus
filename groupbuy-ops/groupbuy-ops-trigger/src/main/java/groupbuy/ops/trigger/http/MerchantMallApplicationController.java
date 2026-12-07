package groupbuy.ops.trigger.http;

import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.MallApplicationDTO.Progress;
import groupbuy.ops.api.dto.MallApplicationDTO.Submit;
import groupbuy.ops.domain.onboarding.MallApplication;
import groupbuy.ops.domain.onboarding.MallApplicationService;
import groupbuy.ops.domain.onboarding.MallApplicationService.Details;
import groupbuy.ops.trigger.http.MerchantServiceAuthorization.Actor;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/** 供商家后端代申请人提交入驻及查询进度。 */
@RestController
@RequestMapping(MerchantServiceAuthorization.BASE + "/onboarding/applications")
public class MerchantMallApplicationController {

    private final MallApplicationService service;

    public MerchantMallApplicationController(MallApplicationService service) {
        this.service = service;
    }

    /** 提交商城入驻申请。 */
    @PostMapping
    public OpsResponse<Progress> submit(@RequestAttribute(MerchantServiceAuthorization.REQUEST_ACTOR) Actor actor,
                                        @Valid @RequestBody Submit request) {
        return OpsResponse.success(progress(service.submit(applicant(actor, request.mallId()), details(request))));
    }

    /** 查询本人申请的进度。 */
    @GetMapping("/{id}")
    public OpsResponse<Progress> detail(@RequestAttribute(MerchantServiceAuthorization.REQUEST_ACTOR) Actor actor,
                                        @PathVariable long id) {
        MallApplication row = service.applicantDetail(applicant(actor, null), id);
        applicant(actor, row.mallId());
        return OpsResponse.success(progress(row));
    }

    /** 驳回后补齐原申请资料。 */
    @PostMapping("/{id}/resubmit")
    public OpsResponse<Progress> resubmit(
            @RequestAttribute(MerchantServiceAuthorization.REQUEST_ACTOR) Actor actor, @PathVariable long id,
            @Valid @RequestBody Submit request) {
        return OpsResponse.success(progress(service.resubmit(applicant(actor, request.mallId()), id, details(request))));
    }

    private String applicant(Actor actor, String mallId) {
        if (actor.merchantId() != null || (mallId != null && actor.mallId() != null && !actor.mallId().equals(mallId))) {
            throw new OpsException(OpsError.FORBIDDEN);
        }
        return actor.actorId();
    }

    private Details details(Submit request) {
        return new Details(request.mallId(), request.name(), request.callbackUrl(), request.contactName(),
                request.contactInfo());
    }

    private Progress progress(MallApplication row) {
        return new Progress(row.id(), row.mallId(), row.name(), row.callbackUrl(), row.contactName(), row.contactInfo(),
                row.status().name(), row.rejectionReason(), row.createdAt(), row.updatedAt());
    }
}
