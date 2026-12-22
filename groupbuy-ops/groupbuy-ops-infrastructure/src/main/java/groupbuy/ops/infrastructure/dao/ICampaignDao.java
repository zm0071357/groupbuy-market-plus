package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 大促持久化语句与只读行映射。 */
public interface ICampaignDao {
    List<Access> access(@Param("accountId") long accountId, @Param("applicantId") String applicantId);
    List<Grant> grants(@Param("mallId") String mallId, @Param("after") long after, @Param("limit") int limit);
    boolean accountExists(@Param("accountId") long accountId);
    void saveGrant(@Param("mallId") String mallId, @Param("grant") Grant grant);
    void reserveGuard(@Param("mallId") String mallId);
    String lockMall(@Param("mallId") String mallId);
    boolean overlaps(@Param("campaign") Campaign campaign);

    void insertCampaign(Map<String, Object> row);
    CampaignRow find(@Param("mallId") String mallId, @Param("id") long id, @Param("lock") boolean lock);
    List<CampaignRow> campaigns(@Param("mallId") String mallId, @Param("after") long after,
                                @Param("limit") int limit, @Param("publicOnly") boolean publicOnly);
    int updateCampaign(@Param("campaign") Campaign campaign, @Param("rules") String rules);

    SubmissionRow findSubmission(@Param("mallId") String mallId, @Param("campaignId") long campaignId,
                                 @Param("id") long id, @Param("lock") boolean lock);
    SubmissionRow findProduct(@Param("mallId") String mallId, @Param("campaignId") long campaignId,
                              @Param("shopId") long shopId, @Param("goodsId") String goodsId);
    SubmissionRow findScopedSkuForUpdate(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                         @Param("campaignId") long campaignId, @Param("skuId") String skuId);
    void insertSubmission(Map<String, Object> row);
    List<SubmissionRow> submissions(@Param("mallId") String mallId, @Param("campaignId") long campaignId,
                                    @Param("shopId") Long shopId, @Param("after") long after, @Param("limit") int limit);
    int revise(@Param("application") Submission application, @Param("offer") String offer);
    int transition(@Param("application") Submission application, @Param("status") SubmissionStatus status,
                   @Param("reason") String reason, @Param("activityId") Long activityId,
                   @Param("needsOffline") boolean needsOffline, @Param("retryAfter") Instant retryAfter);
    void closeCampaignSubmissions(@Param("campaign") Campaign campaign, @Param("now") Instant now);
    void expireAudits(@Param("now") Instant now);
    List<SubmissionRow> duePublishing(@Param("now") Instant now, @Param("limit") int limit);
    List<SubmissionRow> dueOffline(@Param("now") Instant now, @Param("limit") int limit);
    List<CampaignRow> dueEnding(@Param("now") Instant now, @Param("limit") int limit);

    record CampaignRow(long id, String mallId, String name, String description, Instant enrollStart,
                       Instant enrollEnd, Instant startAt, Instant endAt, String rules, CampaignStatus status) {}
    record SubmissionRow(long id, long campaignId, String mallId, long shopId, String merchantId, String offer,
                         SubmissionStatus status, String reason, Long activityId, boolean needsOffline) {}
}
