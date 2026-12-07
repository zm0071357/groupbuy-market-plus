package groupbuy.ops.trigger.http;

import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.CampaignDTO;
import groupbuy.ops.domain.campaign.CampaignService;
import groupbuy.ops.domain.campaign.CampaignSubmissionService;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 商家后端按已授权的商城和店铺查询、提交商品报名。 */
@RestController
@RequestMapping(MerchantServiceAuthorization.BASE)
public class MerchantCampaignController {
    private final CampaignService campaigns;
    private final CampaignSubmissionService submissions;

    public MerchantCampaignController(CampaignService campaigns, CampaignSubmissionService submissions) {
        this.campaigns = campaigns;
        this.submissions = submissions;
    }

    /** 查看所选商城当前可报名的大促。 */
    @GetMapping("/campaigns")
    public OpsResponse<List<CampaignDTO.Detail>> list(
            @RequestAttribute(MerchantServiceAuthorization.REQUEST_ACTOR) MerchantServiceAuthorization.Actor actor,
            @RequestParam(defaultValue = "0") long afterId, @RequestParam(defaultValue = "30") int limit) {
        if (actor.mallId() == null) throw new OpsException(OpsError.FORBIDDEN);
        return OpsResponse.success(campaigns.list(afterId, limit, actor.mallId()).stream()
                .map(campaign -> CampaignController.toDto(campaign, List.of(actor.mallId()))).toList());
    }

    /** 提报已授权店铺的商品和拼团价格。 */
    @PostMapping("/campaigns/{id}/submissions")
    public OpsResponse<CampaignDTO.Submission> submit(
            @RequestAttribute(MerchantServiceAuthorization.REQUEST_ACTOR) MerchantServiceAuthorization.Actor actor,
            @PathVariable long id, @RequestBody CampaignDTO.Submit request) {
        return OpsResponse.success(CampaignSubmissionController.toDto(
                submissions.submit(id, actor.mallId(), actor.merchantId(), actor.actorId(), request.goodsId(), request.memberPrice())));
    }

    /** 查看本店商品报名的处理进度。 */
    @GetMapping("/campaign-submissions/{id}")
    public OpsResponse<CampaignDTO.Submission> detail(
            @RequestAttribute(MerchantServiceAuthorization.REQUEST_ACTOR) MerchantServiceAuthorization.Actor actor,
            @PathVariable long id) {
        return OpsResponse.success(CampaignSubmissionController.toDto(
                submissions.detail(id, actor.mallId(), actor.merchantId())));
    }
}
