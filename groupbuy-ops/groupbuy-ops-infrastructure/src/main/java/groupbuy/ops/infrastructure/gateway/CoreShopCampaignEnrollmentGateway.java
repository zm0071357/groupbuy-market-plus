package groupbuy.ops.infrastructure.gateway;

import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.Campaign;
import groupbuy.ops.domain.activity.campaign.adapter.port.ShopCampaignCorePort;
import groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Enrollment;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** 复用核心固定价请求契约，大促使用独立的发布命名空间。 */
@Component
public class CoreShopCampaignEnrollmentGateway implements ShopCampaignCorePort {
    private static final String ROUTE = "shop-campaign";
    private final CoreShopDailyGateway client;

    public CoreShopCampaignEnrollmentGateway(CoreShopDailyGateway client) {
        this.client = client;
    }

    @Override
    public Optional<String> find(Enrollment enrollment) {
        return client.find(reference(enrollment, null), ROUTE);
    }

    @Override
    public String activate(Campaign campaign, Enrollment enrollment) {
        var offer = enrollment.approved().offer();
        var rules = "OLD_BRINGS_NEW".equals(offer.playType()) ? campaign.draft().rules() : null;
        var spec = new ShopDailyActivity.Spec(enrollment.skuId(), campaign.draft().name(), offer.playType(),
                enrollment.startAt(), enrollment.endAt(), offer.validMinutes(), 1, offer.tiers().stream()
                .map(tier -> new ShopDailyActivity.Tier(tier.targetCount(), tier.memberPrice(), tier.leaderPrice())).toList(),
                offer.skipGroupPrice(), rules == null ? null : rules.customerNewDays(),
                rules == null ? null : rules.customerMaxCompletedOrders());
        return client.open(reference(enrollment, spec), ROUTE);
    }

    @Override
    public void stop(Enrollment enrollment) {
        client.end(reference(enrollment, null), ROUTE);
    }

    private static ShopDailyActivity reference(Enrollment enrollment, ShopDailyActivity.Spec spec) {
        return new ShopDailyActivity(Long.toString(enrollment.id()), enrollment.mallId(), enrollment.merchantId(),
                enrollment.externalShopId(), enrollment.version(), ShopDailyActivity.Status.ACTIVE, spec,
                enrollment.goodsName(), enrollment.approved() == null ? null : enrollment.approved().originalPrice(),
                enrollment.publicationId(), enrollment.activityId(), enrollment.reason(), enrollment.nextAttemptAt());
    }
}
