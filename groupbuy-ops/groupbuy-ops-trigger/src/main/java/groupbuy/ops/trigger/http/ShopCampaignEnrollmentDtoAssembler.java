package groupbuy.ops.trigger.http;

import groupbuy.ops.api.activity.campaign.dto.ShopCampaignEnrollmentDTO.*;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Enrollment;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.EnrollmentInput;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.PriceSnapshot;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.PriceTier;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;

import java.util.function.Function;

/** 转换大促报名视图，保留批准方案和待审方案的独立报价。 */
final class ShopCampaignEnrollmentDtoAssembler {
    private ShopCampaignEnrollmentDtoAssembler() {}

    static Campaign campaign(ShopCampaignEnrollmentModels.CampaignCard row) {
        var campaign = row.campaign();
        var draft = campaign.draft();
        var rules = draft.rules();
        return new Campaign(Long.toString(campaign.id()), draft.name(), draft.description(), campaign.status().name(),
                draft.enrollStart(), draft.enrollEnd(), draft.startAt(), draft.endAt(),
                rules.plays().stream().map(play -> "TIERED".equals(play.name()) ? "LADDER" : play.name()).toList(),
                rules.strategies().stream().map(Enum::name).toList(), rules.minPeople(), rules.maxPeople(),
                rules.minMinutes(), rules.maxMinutes(), row.submittedSkus(), rules.requiredAudienceTagId(),
                rules.requiredAudienceTagIds(), rules.audienceTagMatchMode(), rules.virtualGroupEnabled());
    }

    static Submission submission(Enrollment row) {
        return new Submission(Long.toString(row.id()), Long.toString(row.campaignId()), row.campaignName(), row.merchantId(), row.shopName(),
                row.skuId(), row.goodsName(), row.version(), row.status().name(), row.reviewStatus().name(), row.reason(),
                row.reviewReason(), row.activityId(), row.submittedAt(), row.startAt(), row.endAt(),
                offer(row.approved()), offer(row.pending()));
    }

    static EnrollmentInput input(Submit request) {
        return new EnrollmentInput(request.skuId(), request.playType(), request.validMinutes(),
                request.tiers() == null ? null : request.tiers().stream().map(tier -> new PriceTier(tier.targetCount(),
                        tier.memberPrice(), tier.leaderPrice(), tier.strategy(), tier.amount(), tier.threshold(), tier.minimumRealPaidCount())).toList(),
                request.skipGroupPrice());
    }

    static SkuPage skus(ShopSkuPort.Page page) {
        return new SkuPage(page.items().stream().map(row -> new Sku(row.skuId(), row.name(), row.specification(),
                row.imageUrl(), row.originalPrice(), row.status())).toList(), page.nextCursor());
    }

    private static Offer offer(PriceSnapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        var value = snapshot.offer();
        return new Offer(value.skuId(), value.playType(), value.validMinutes(), value.tiers().stream()
                .map(tier -> new Tier(tier.targetCount(), tier.memberPrice(), tier.leaderPrice(), tier.strategy(),
                        tier.amount(), tier.threshold(), tier.minimumRealPaidCount())).toList(), value.skipGroupPrice(), snapshot.originalPrice(),
                snapshot.goodsName(), snapshot.submittedAt());
    }

    static <A,B> Page<B> page(ShopCampaignEnrollmentModels.Page<A> source, Function<A,B> mapper) {
        return new Page<>(source.items().stream().map(mapper).toList(), source.page(), source.size(), source.hasMore());
    }
}
