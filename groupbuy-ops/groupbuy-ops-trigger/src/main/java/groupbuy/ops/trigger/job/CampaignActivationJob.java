package groupbuy.ops.trigger.job;

import groupbuy.ops.domain.campaign.CampaignRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** 定期结束已超过活动期限的大促。 */
@Component
@ConditionalOnProperty(name = "groupbuy.ops.campaign-job-enabled", havingValue = "true", matchIfMissing = true)
public class CampaignActivationJob {
    private final CampaignRepository repository;

    public CampaignActivationJob(CampaignRepository repository) {
        this.repository = repository;
    }

    /** 更新截至当前时刻已到期的大促。 */
    @Scheduled(fixedDelayString = "${groupbuy.ops.campaign-job-interval-ms:10000}", initialDelayString = "10000")
    public void activate() {
        repository.expireCampaigns(Instant.now());
    }
}
