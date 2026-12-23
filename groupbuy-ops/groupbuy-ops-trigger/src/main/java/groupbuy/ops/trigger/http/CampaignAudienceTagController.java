package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Page;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.activity.campaign.MallCampaignCaseService;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.domain.mall.catalog.service.MallAudienceTagService;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 通过商家会话验证大促发布权限后提供当前可选标签。 */
@MerchantFeatureComponent
@MerchantApiEndpoint
@RestController
public class CampaignAudienceTagController {
    private final MallCampaignCaseService campaigns;
    private final MallAudienceTagService tags;

    public CampaignAudienceTagController(MallCampaignCaseService campaigns, MallAudienceTagService tags) {
        this.campaigns = campaigns;
        this.tags = tags;
    }

    /** 查询当前会话有权发布大促的商城标签。 */
    @GetMapping("/merchant/api/v1/malls/{mallId}/campaigns/audience-tags")
    public ResponseEntity<Response<Page>> list(@PathVariable String mallId,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String cursor,
                                               @RequestParam(defaultValue = "20") int limit) {
        campaigns.options(MerchantSessionInterceptor.requireIdentity(), mallId);
        return MallAudienceTagDtoAssembler.page(tags.list(mallId, keyword, cursor, limit, Scope.MALL));
    }
}
