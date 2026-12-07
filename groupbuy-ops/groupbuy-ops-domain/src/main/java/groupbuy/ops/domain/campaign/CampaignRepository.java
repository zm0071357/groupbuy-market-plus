package groupbuy.ops.domain.campaign;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 大促与报名在同一事务内完成必要的状态检查和写入。 */
public interface CampaignRepository {
    Campaign find(long id, boolean lock);
    List<Campaign> list(long afterId, int limit, String mallId, Instant time);
    long create(Campaign.Draft draft);
    void update(long id, Campaign.Draft draft);
    void updateStatus(long id, Campaign.Status status);
    CampaignSubmission submission(long id, boolean lock);
    CampaignSubmission submission(long campaignId, String mallId, String merchantId, String goodsId);
    List<CampaignSubmission> submissions(long afterId, int limit, Long campaignId, CampaignSubmission.Status status);
    void lockProduct(CampaignSubmission submission);
    boolean hasCompetingApproval(Campaign campaign, CampaignSubmission submission);
    long createSubmission(long campaignId, String mallId, String merchantId, String goodsId, BigDecimal price,
                          String submitter);
    void resubmit(long id, BigDecimal price, String submitter);
    void updateSubmission(long id, CampaignSubmission.Status status, String reason, Long activityId, Instant retryAfter);
    boolean hasPublishedProducts(long campaignId);
    void expireCampaigns(Instant time);
    boolean retryDeferred(long id, Instant time);
    List<Long> due(Instant time, int limit);
    long count(CampaignSubmission.Status status);
}
