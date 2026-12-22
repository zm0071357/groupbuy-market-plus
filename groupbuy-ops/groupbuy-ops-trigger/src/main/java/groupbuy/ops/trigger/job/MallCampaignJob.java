package groupbuy.ops.trigger.job;

import groupbuy.ops.cases.activity.campaign.MallCampaignCaseService;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 关闭超时审核、发布已审核商品，并补偿失败的商城大促操作。 */
@MerchantFeatureComponent
@Component
@ConditionalOnProperty(name = "groupbuy.ops.campaign.job.enabled", havingValue = "true", matchIfMissing = true)
public class MallCampaignJob {
    private final MallCampaignCaseService campaigns;

    public MallCampaignJob(MallCampaignCaseService campaigns) {
        this.campaigns = campaigns;
    }

    @Scheduled(initialDelay = 15000, fixedDelayString = "${groupbuy.ops.campaign.job.interval-ms:5000}")
    public void advance() {
        campaigns.advance();
    }
}
