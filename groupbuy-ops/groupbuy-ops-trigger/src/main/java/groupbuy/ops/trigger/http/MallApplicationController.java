package groupbuy.ops.trigger.http;

import cn.dev33.satoken.annotation.SaCheckPermission;
import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.MallApplicationDTO;
import groupbuy.ops.api.dto.ParameterConfigurationDTO.CredentialResponse;
import groupbuy.ops.domain.onboarding.MallApplication;
import groupbuy.ops.domain.onboarding.MallApplication.Status;
import groupbuy.ops.domain.onboarding.MallApplicationService;
import groupbuy.ops.domain.system.SessionIdentity;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

import static groupbuy.ops.domain.onboarding.MallApplicationService.COMMISSION;
import static groupbuy.ops.domain.onboarding.MallApplicationService.LIST;
import static groupbuy.ops.domain.onboarding.MallApplicationService.REVIEW;

/** 运营人员查看、审核和开通商城入驻申请。 */
@RestController
@RequestMapping(OpsWebSecurityConfig.API_BASE + "/onboarding/applications")
public class MallApplicationController {

    private final MallApplicationService service;

    public MallApplicationController(MallApplicationService service) {
        this.service = service;
    }

    /** 分页查询全部或指定状态的申请。 */
    @SaCheckPermission(LIST)
    @GetMapping
    public OpsResponse<List<MallApplicationDTO.Application>> list(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
            @RequestParam(required = false) Status status, @RequestParam(defaultValue = "0") long afterId,
            @RequestParam(defaultValue = "20") int limit) {
        return OpsResponse.success(service.list(actor.id(), status, afterId, limit).stream()
                .map(this::response).toList());
    }

    /** 查看指定申请。 */
    @SaCheckPermission(LIST)
    @GetMapping("/{id}")
    public OpsResponse<MallApplicationDTO.Application> detail(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor, @PathVariable long id) {
        return OpsResponse.success(response(service.detail(actor.id(), id)));
    }

    /** 通过商城入驻审核。 */
    @SaCheckPermission(REVIEW)
    @PostMapping("/{id}/approve")
    public OpsResponse<MallApplicationDTO.Application> approve(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor, @PathVariable long id) {
        return OpsResponse.success(response(service.approve(actor.id(), id)));
    }

    /** 驳回申请并反馈原因。 */
    @SaCheckPermission(REVIEW)
    @PostMapping("/{id}/reject")
    public OpsResponse<MallApplicationDTO.Application> reject(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor, @PathVariable long id,
            @Valid @RequestBody MallApplicationDTO.Reject request) {
        return OpsResponse.success(response(service.reject(actor.id(), id, request.reason())));
    }

    /** 保存商城联调结果。 */
    @SaCheckPermission(REVIEW)
    @PostMapping("/{id}/commission")
    public OpsResponse<MallApplicationDTO.Application> commission(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor, @PathVariable long id,
            @Valid @RequestBody MallApplicationDTO.Commission request) {
        return OpsResponse.success(response(service.commission(actor.id(), id, request.passed(), request.note())));
    }

    /** 正式开通商城，重试只确认状态，凭证明文禁止缓存。 */
    @SaCheckPermission(COMMISSION)
    @PostMapping("/{id}/open")
    public ResponseEntity<OpsResponse<CredentialResponse>> open(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor, @PathVariable long id) {
        var result = service.open(actor.id(), id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(OpsResponse.success(new CredentialResponse(result.mallId(), result.token())));
    }

    private MallApplicationDTO.Application response(MallApplication row) {
        return new MallApplicationDTO.Application(row.id(), row.mallId(), row.name(), row.callbackUrl(),
                row.contactName(), row.contactInfo(), row.status().name(), row.rejectionReason(),
                row.commissionPassed(), row.commissionNote(), row.createdAt(), row.updatedAt());
    }
}
