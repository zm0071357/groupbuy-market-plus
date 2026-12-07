package groupbuy.ops.trigger.http;

import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.CampaignDTO;
import groupbuy.ops.domain.campaign.CampaignService;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 商家后端按已授权的商城查询可报名大促。 */
@RestController
@RequestMapping(MerchantServiceAuthorization.BASE)
public class MerchantCampaignController {
    private final CampaignService campaigns;

    public MerchantCampaignController(CampaignService campaigns) {
        this.campaigns = campaigns;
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
}
