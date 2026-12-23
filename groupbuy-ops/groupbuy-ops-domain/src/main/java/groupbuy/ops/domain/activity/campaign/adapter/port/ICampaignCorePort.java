package groupbuy.ops.domain.activity.campaign.adapter.port;

import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;

import java.util.List;

/** 大促商品校验、生效和关停由核心服务处理。 */
public interface ICampaignCorePort {
    List<Product> products(String mallId, String merchantId, long after, int limit);
    void preview(Campaign campaign, String merchantId, Offer offer);
    Published publish(Campaign campaign, Submission submission);
    void offline(long submissionId);

    /** 关停时可明确标记为平台违规下架。 */
    void offline(long submissionId, boolean platformTakedown);

    record Published(Long activityId, String rejectedReason, boolean retryable) {}
}
