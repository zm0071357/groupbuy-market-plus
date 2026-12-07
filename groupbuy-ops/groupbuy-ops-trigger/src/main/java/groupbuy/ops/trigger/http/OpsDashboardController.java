package groupbuy.ops.trigger.http;

import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.domain.campaign.CampaignService;
import groupbuy.ops.domain.campaign.CampaignSubmissionService;
import groupbuy.ops.domain.onboarding.MallApplication;
import groupbuy.ops.domain.onboarding.MallApplicationService;
import groupbuy.ops.domain.system.SessionIdentity;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

/** 按当前运营账号的权限汇总可处理的待办。 */
@RestController
public class OpsDashboardController {
    private final MallApplicationService applications;
    private final CampaignSubmissionService submissions;

    public OpsDashboardController(MallApplicationService applications, CampaignSubmissionService submissions) {
        this.applications = applications;
        this.submissions = submissions;
    }

    /** 无权限的业务计数为空，与零条待办区分。 */
    @GetMapping(OpsWebSecurityConfig.API_BASE + "/dashboard")
    public OpsResponse<Pending> pending(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor) {
        boolean onboarding = allows(actor, "onboarding:application:list");
        boolean campaign = allows(actor, CampaignService.REVIEW);
        if (!onboarding && !campaign) throw new OpsException(OpsError.FORBIDDEN);
        return OpsResponse.success(new Pending(
                onboarding ? applications.count(MallApplication.Status.PENDING_REVIEW) : null,
                onboarding ? applications.count(MallApplication.Status.PENDING_OPEN) : null,
                campaign ? submissions.pendingCount() : null));
    }

    private boolean allows(SessionIdentity actor, String permission) {
        return actor.permissions().stream().anyMatch(grant -> permission.equals(grant.code()));
    }

    /** 待审入驻、待开通商城和待审商品的计数。 */
    public record Pending(Long pendingApplications, Long pendingOpening, Long pendingSubmissions) {}
}
