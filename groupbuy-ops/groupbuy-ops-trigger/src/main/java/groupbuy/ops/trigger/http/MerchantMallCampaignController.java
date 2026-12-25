package groupbuy.ops.trigger.http;

import groupbuy.ops.api.activity.campaign.dto.MallCampaignDTO.*;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.activity.campaign.MallCampaignCaseService;
import groupbuy.ops.cases.activity.campaign.ShopCampaignEnrollmentCase;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.function.Function;

/** 大促管理和商品报名使用商家平台会话中的商城或店铺归属。 */
@MerchantApiEndpoint
@MerchantFeatureComponent
@RestController
@RequestMapping("/merchant/api/v1")
public class MerchantMallCampaignController {
    private static final String MALL = "/malls/{mallId}/campaigns";
    private static final String SHOP = "/shops/{shopId}/campaigns";
    private static final String GRANTS = "/malls/{mallId}/campaign-grants";
    private final MallCampaignCaseService campaigns;
    private final ShopCampaignEnrollmentCase workspaceEnrollments;

    public MerchantMallCampaignController(MallCampaignCaseService campaigns, ShopCampaignEnrollmentCase workspaceEnrollments) {
        this.campaigns = campaigns;
        this.workspaceEnrollments = workspaceEnrollments;
    }

    @GetMapping("/campaign-access")
    public Response<List<AccessResponseDTO>> access() {
        return Response.success(campaigns.access(actor()).stream()
                .map(a -> new AccessResponseDTO(a.mallId(), a.canPublish(), a.canReview(), a.canManageGrants())).toList());
    }

    @GetMapping(GRANTS)
    public Response<List<GrantDTO>> grants(@PathVariable String mallId,
                                          @RequestParam(defaultValue = "0") long afterId,
                                          @RequestParam(defaultValue = "20") int limit) {
        return Response.success(campaigns.grants(actor(), mallId, afterId, limit).stream()
                .map(g -> new GrantDTO(Long.toString(g.accountId()), g.canPublish(), g.canReview())).toList());
    }

    @PutMapping(GRANTS)
    public Response<Void> saveGrant(@PathVariable String mallId, @RequestBody GrantDTO request) {
        if (request.canPublish() == null || request.canReview() == null) {
            throw invalid();
        }
        campaigns.saveGrant(actor(), mallId,
                new Grant(id(request.accountId()), request.canPublish(), request.canReview()));
        return Response.success(null);
    }

    @GetMapping(MALL)
    public Response<List<CampaignResponseDTO>> mallList(@PathVariable String mallId,
                                                        @RequestParam(defaultValue = "0") long afterId,
                                                        @RequestParam(defaultValue = "20") int limit) {
        return list(campaigns.listForMall(actor(), mallId, afterId, limit), MerchantMallCampaignController::campaign);
    }

    /** 查询商城当前对大促开放的选项，仅供有大促发布权限的账号使用。 */
    @GetMapping(MALL + "/options")
    public Response<CampaignOptionsDTO> options(@PathVariable String mallId) {
        var policy = campaigns.options(actor(), mallId);
        List<String> plays = policy.playTypes().stream()
                .map(play -> "LADDER".equals(play) ? "TIERED" : play).toList();
        return Response.success(new CampaignOptionsDTO(plays, policy.discountStrategies()));
    }

    @GetMapping(MALL + "/{id}")
    public Response<CampaignResponseDTO> mallDetail(@PathVariable String mallId, @PathVariable long id) {
        return Response.success(campaign(campaigns.detailForMall(actor(), mallId, id)));
    }

    @PostMapping(MALL)
    public Response<CampaignResponseDTO> create(@PathVariable String mallId, @RequestBody CampaignRequestDTO request) {
        return Response.success(campaign(campaigns.create(actor(), mallId, draft(request))));
    }

    @PutMapping(MALL + "/{id}")
    public Response<CampaignResponseDTO> edit(@PathVariable String mallId, @PathVariable long id,
                                               @RequestBody CampaignRequestDTO request) {
        return Response.success(campaign(campaigns.edit(actor(), mallId, id, draft(request), hasAudience(request))));
    }

    @PostMapping(MALL + "/{id}/publish")
    public Response<CampaignResponseDTO> publish(@PathVariable String mallId, @PathVariable long id) {
        return Response.success(campaign(campaigns.publish(actor(), mallId, id)));
    }

    @PostMapping(MALL + "/{id}/end")
    public Response<CampaignResponseDTO> end(@PathVariable String mallId, @PathVariable long id) {
        var ended = campaigns.end(actor(), mallId, id);
        workspaceEnrollments.campaignEnded(mallId, id);
        return Response.success(campaign(ended));
    }

    @GetMapping(MALL + "/{id}/submissions")
    public Response<List<SubmissionResponseDTO>> mallSubmissions(@PathVariable String mallId, @PathVariable long id,
                                                                  @RequestParam(defaultValue = "0") long afterId,
                                                                  @RequestParam(defaultValue = "20") int limit) {
        return list(campaigns.mallSubmissions(actor(), mallId, id, afterId, limit), MerchantMallCampaignController::submission);
    }

    @PostMapping(MALL + "/{id}/submissions/{sid}/review")
    public Response<SubmissionResponseDTO> review(@PathVariable String mallId, @PathVariable long id,
                                                  @PathVariable long sid, @RequestBody ReviewRequestDTO request) {
        if (request.approved() == null) {
            throw invalid();
        }
        return Response.success(submission(campaigns.review(actor(), mallId, id, sid, request.approved(), request.reason())));
    }

    @PostMapping(MALL + "/{id}/submissions/{sid}/offline")
    public Response<SubmissionResponseDTO> forceOffline(@PathVariable String mallId, @PathVariable long id, @PathVariable long sid) {
        return Response.success(submission(campaigns.forceOffline(actor(), mallId, id, sid)));
    }

    @GetMapping(SHOP)
    public Response<List<CampaignResponseDTO>> shopList(@PathVariable long shopId,
                                                         @RequestParam(defaultValue = "0") long afterId,
                                                         @RequestParam(defaultValue = "20") int limit) {
        return list(campaigns.listForShop(actor(), shopId, afterId, limit), MerchantMallCampaignController::campaign);
    }

    @GetMapping("/shops/{shopId}/campaign-products")
    public Response<List<ProductResponseDTO>> products(@PathVariable long shopId,
                                                        @RequestParam(defaultValue = "0") long afterId,
                                                        @RequestParam(defaultValue = "20") int limit) {
        return list(campaigns.products(actor(), shopId, afterId, limit),
                product -> new ProductResponseDTO(product.id(), product.goodsId(), product.name(), product.originalPrice()));
    }

    @GetMapping(SHOP + "/{id}/submissions")
    public Response<List<SubmissionResponseDTO>> shopSubmissions(@PathVariable long shopId, @PathVariable long id,
                                                                  @RequestParam(defaultValue = "0") long afterId,
                                                                  @RequestParam(defaultValue = "20") int limit) {
        return list(campaigns.shopSubmissions(actor(), shopId, id, afterId, limit), MerchantMallCampaignController::submission);
    }

    @PutMapping(SHOP + "/{id}/submissions")
    public Response<SubmissionResponseDTO> submit(@PathVariable long shopId, @PathVariable long id,
                                                  @RequestBody OfferRequestDTO request) {
        return Response.success(submission(campaigns.submit(actor(), shopId, id, offer(request))));
    }

    @PostMapping(SHOP + "/{id}/submissions/{sid}/withdraw")
    public Response<SubmissionResponseDTO> withdraw(@PathVariable long shopId, @PathVariable long id, @PathVariable long sid) {
        return Response.success(submission(campaigns.withdraw(actor(), shopId, id, sid)));
    }

    @PostMapping(SHOP + "/{id}/submissions/{sid}/offline")
    public Response<SubmissionResponseDTO> shopOffline(@PathVariable long shopId, @PathVariable long id, @PathVariable long sid) {
        return Response.success(submission(campaigns.shopOffline(actor(), shopId, id, sid)));
    }

    private static Draft draft(CampaignRequestDTO request) {
        boolean hasRules = request.plays() != null || request.strategies() != null || request.minPeople() != null
                || request.maxPeople() != null || request.minMinutes() != null || request.maxMinutes() != null
                || request.customerNewDays() != null || request.customerMaxCompletedOrders() != null
                || hasAudience(request) || request.audienceTagMatchMode() != null || request.virtualGroupEnabled() != null;
        Rules rules = hasRules ? new Rules(enumList(Play.class, request.plays()), enumList(Strategy.class, request.strategies()),
                integer(request.minPeople()), integer(request.maxPeople()), integer(request.minMinutes()), integer(request.maxMinutes()),
                request.customerNewDays(), request.customerMaxCompletedOrders(), request.requiredAudienceTagId(),
                request.requiredAudienceTagIds(), request.audienceTagMatchMode(), Boolean.TRUE.equals(request.virtualGroupEnabled())) : null;
        return new Draft(request.name(), request.description(), request.enrollStart(), request.enrollEnd(), request.startAt(), request.endAt(), rules);
    }

    private static boolean hasAudience(CampaignRequestDTO request) {
        return request.requiredAudienceTagId() != null || request.requiredAudienceTagIds() != null;
    }

    private static Offer offer(OfferRequestDTO request) {
        if (request.tiers() == null || request.tiers().size() > 10) {
            throw invalid();
        }
        List<Tier> tiers = request.tiers().stream().map(tier -> {
            if (tier == null) {
                throw invalid();
            }
            return new Tier(tier.people(), enumValue(Strategy.class, tier.strategy()), tier.amount(), tier.threshold(), tier.minimumRealPaidCount());
        }).toList();
        return new Offer(request.goodsId(), enumValue(Play.class, request.play()), request.validMinutes(), tiers);
    }

    private static CampaignResponseDTO campaign(Campaign campaign) {
        Draft d = campaign.draft();
        Rules rules = d.rules();
        return new CampaignResponseDTO(Long.toString(campaign.id()), campaign.mallId(), d.name(), d.description(),
                d.enrollStart(), d.enrollEnd(), d.startAt(), d.endAt(), rules.plays().stream().map(Enum::name).toList(),
                rules.strategies().stream().map(Enum::name).toList(), rules.minPeople(), rules.maxPeople(),
                rules.minMinutes(), rules.maxMinutes(), campaign.status().name(),
                rules.customerNewDays(), rules.customerMaxCompletedOrders(), rules.requiredAudienceTagId(),
                rules.requiredAudienceTagIds(), rules.audienceTagMatchMode(), rules.virtualGroupEnabled());
    }

    private static SubmissionResponseDTO submission(Submission row) {
        Offer offer = row.offer();
        List<TierDTO> tiers = offer.tiers().stream()
                .map(t -> new TierDTO(t.people(), t.strategy().name(), t.amount(), t.threshold(), t.minimumRealPaidCount())).toList();
        return new SubmissionResponseDTO(Long.toString(row.id()), Long.toString(row.shopId()), offer.goodsId(),
                offer.play().name(), offer.validMinutes(), tiers, row.status().name(), row.reason(),
                row.activityId() == null ? null : row.activityId().toString(), row.needsOffline());
    }

    private static <A, B> Response<List<B>> list(List<A> rows, Function<A, B> convert) {
        return Response.success(rows.stream().map(convert).toList());
    }

    private static MerchantIdentityVO actor() {
        return MerchantSessionInterceptor.requireIdentity();
    }

    private static <T extends Enum<T>> List<T> enumList(Class<T> type, List<String> values) {
        if (values == null || values.size() > type.getEnumConstants().length) {
            throw invalid();
        }
        return values.stream().map(value -> enumValue(type, value)).toList();
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, String value) {
        if (value == null) {
            throw invalid();
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException failure) {
            throw invalid();
        }
    }

    private static int integer(Integer value) {
        if (value == null) {
            throw invalid();
        }
        return value;
    }

    private static long id(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException failure) {
            throw invalid();
        }
    }

    private static MerchantException invalid() {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
    }
}
