package groupbuy.ops.trigger.job;

import groupbuy.ops.cases.activity.campaign.ShopCampaignEnrollmentLifecycle;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 调度新版店铺大促的审核超时、商品复核和下架补偿。 */
@MerchantFeatureComponent
@Component
@ConditionalOnProperty(name = "groupbuy.shop.campaign.scheduler-enabled", havingValue = "true")
public class ShopCampaignEnrollmentJob {
    private final ShopCampaignEnrollmentLifecycle lifecycle;

    public ShopCampaignEnrollmentJob(ShopCampaignEnrollmentLifecycle lifecycle) {
        this.lifecycle = lifecycle;
    }

    @Scheduled(initialDelay = 15000, fixedDelayString = "${groupbuy.shop.campaign.scheduler-interval-ms:5000}")
    public void advance() {
        lifecycle.advance();
    }
}
