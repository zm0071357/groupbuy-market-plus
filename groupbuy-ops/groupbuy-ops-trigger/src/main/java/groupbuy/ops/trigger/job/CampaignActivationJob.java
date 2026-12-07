package groupbuy.ops.trigger.job;

import groupbuy.ops.domain.campaign.CampaignSubmissionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定期落实商品的发布和结束，逐条处理使失败的商品可以独立重试。 */
@Component
@ConditionalOnProperty(name = "groupbuy.ops.campaign-job-enabled", havingValue = "true", matchIfMissing = true)
public class CampaignActivationJob {
    private static final Logger LOG = LoggerFactory.getLogger(CampaignActivationJob.class);
    private final CampaignSubmissionService service;

    public CampaignActivationJob(CampaignSubmissionService service) {
        this.service = service;
    }

    /** 本轮任务按报名号扫描。 */
    @Scheduled(fixedDelayString = "${groupbuy.ops.campaign-job-interval-ms:10000}", initialDelayString = "10000")
    public void activate() {
        for (long id : service.due()) {
            try {
                service.reconcile(id);
            } catch (RuntimeException failure) {
                LOG.warn("更新大促商品状态失败，报名编号 {}", id, failure);
            }
        }
    }
}
