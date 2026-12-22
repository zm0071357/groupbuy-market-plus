package groupbuy.ops.domain.activity.campaign.adapter.repository;

import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;

import java.time.Instant;
import java.util.List;

/** 大促及报名的事务内读写和待执行任务查询。 */
public interface ICampaignRepository {
    List<Access> access(long accountId);
    List<Grant> grants(String mallId, long after, int limit);
    boolean accountExists(long accountId);
    void saveGrant(String mallId, Grant grant);
    void lockMall(String mallId);
    boolean overlaps(Campaign campaign);
    long insertCampaign(String mallId, Draft draft);
    Campaign find(String mallId, long id, boolean lock);
    List<Campaign> campaigns(String mallId, long after, int limit, boolean publicOnly);
    void updateCampaign(Campaign campaign);
    Submission findSubmission(String mallId, long campaignId, long id, boolean lock);
    Submission findProduct(String mallId, long campaignId, long shopId, String goodsId);
    /** 锁定归属内旧版报名，同场同店同 SKU 至多一笔。 */
    Submission findScopedSkuForUpdate(String mallId, String merchantId, long campaignId, String skuId);
    long insertSubmission(Campaign campaign, long shopId, String merchantId, long actorId, Offer offer);
    List<Submission> submissions(String mallId, long campaignId, Long shopId, long after, int limit);
    void revise(Submission application, Offer offer);
    boolean transition(Submission application, SubmissionStatus status, String reason, Long activityId,
                       boolean needsOffline, Instant retryAfter);
    void closeCampaignSubmissions(Campaign campaign, Instant now);
    void expireAudits(Instant now);
    List<Submission> duePublishing(Instant now, int limit);
    List<Submission> dueOffline(Instant now, int limit);
    List<Campaign> dueEnding(Instant now, int limit);
}
