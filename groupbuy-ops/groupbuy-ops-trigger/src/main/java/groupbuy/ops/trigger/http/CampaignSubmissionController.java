package groupbuy.ops.trigger.http;

import cn.dev33.satoken.annotation.SaCheckPermission;
import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.CampaignDTO;
import groupbuy.ops.domain.campaign.CampaignSubmission;
import groupbuy.ops.domain.campaign.CampaignSubmissionService;
import groupbuy.ops.domain.system.SessionIdentity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static groupbuy.ops.domain.campaign.CampaignService.REVIEW;

/** 商品报名的运营审核接口。 */
@RestController
@RequestMapping(OpsWebSecurityConfig.API_BASE + "/campaign-submissions")
@SaCheckPermission(REVIEW)
public class CampaignSubmissionController {
    private final CampaignSubmissionService service;

    public CampaignSubmissionController(CampaignSubmissionService service) {
        this.service = service;
    }

    /** 按活动、状态和报名编号分页。 */
    @GetMapping
    public OpsResponse<List<CampaignDTO.Submission>> list(@RequestParam(defaultValue = "0") long afterId,
                                                          @RequestParam(defaultValue = "30") int limit,
                                                          @RequestParam(required = false) Long campaignId,
                                                          @RequestParam(required = false) CampaignSubmission.Status status) {
        return OpsResponse.success(service.list(afterId, limit, campaignId, status).stream()
                .map(CampaignSubmissionController::toDto).toList());
    }

    /** 查询报名和处理结果。 */
    @GetMapping("/{id}")
    public OpsResponse<CampaignDTO.Submission> detail(@PathVariable long id) {
        return OpsResponse.success(toDto(service.detail(id)));
    }

    /** 审核通过后等待统一生效。 */
    @PostMapping("/{id}/approve")
    public OpsResponse<CampaignDTO.Submission> approve(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                                        @PathVariable long id) {
        return OpsResponse.success(toDto(service.review(id, actor.id(), true, null)));
    }

    /** 驳回本次商品报名。 */
    @PostMapping("/{id}/reject")
    public OpsResponse<CampaignDTO.Submission> reject(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                                       @PathVariable long id, @RequestBody CampaignDTO.Reject request) {
        return OpsResponse.success(toDto(service.review(id, actor.id(), false, request.reason())));
    }

    static CampaignDTO.Submission toDto(CampaignSubmission s) {
        return new CampaignDTO.Submission(s.id(), s.campaignId(), s.mallId(), s.merchantId(), s.goodsId(),
                s.memberPrice(), s.status().name(), s.reason(), s.activityId(), s.submitterId());
    }
}
