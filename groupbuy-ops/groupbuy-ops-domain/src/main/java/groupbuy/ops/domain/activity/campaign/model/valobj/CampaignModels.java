package groupbuy.ops.domain.activity.campaign.model.valobj;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 商城大促、报名方案与授权使用的业务值。 */
public final class CampaignModels {
    private CampaignModels() {}

    public enum Play { ORDINARY, TIERED, OLD_BRINGS_NEW, SKIP_GROUP }
    public enum Strategy { ZJ, MJ, ZK, MZK, N }
    public enum CampaignStatus { DRAFT, PUBLISHED, ENDED }
    public enum SubmissionStatus { PENDING, REJECTED, APPROVED, AUDIT_TIMEOUT, WITHDRAWN, ACTIVE, NOT_EFFECTIVE, OFFLINE }
    public record Rules(List<Play> plays, List<Strategy> strategies, int minPeople, int maxPeople,
                        int minMinutes, int maxMinutes) {}
    public record Draft(String name, String description, Instant enrollStart, Instant enrollEnd,
                        Instant startAt, Instant endAt, Rules rules) {}
    public record Campaign(long id, String mallId, Draft draft, CampaignStatus status) {}
    public record Tier(int people, Strategy strategy, BigDecimal amount, BigDecimal threshold) {}
    public record Offer(String goodsId, Play play, int validMinutes, List<Tier> tiers) {}
    public record Submission(long id, long campaignId, String mallId, long shopId, String merchantId,
                             Offer offer, SubmissionStatus status, String reason, Long activityId,
                             boolean needsOffline) {}
    public record Access(String mallId, boolean canPublish, boolean canReview, boolean canManageGrants) {}
    public record Grant(long accountId, boolean canPublish, boolean canReview) {}
    public record Product(String id, String goodsId, String name, BigDecimal originalPrice) {}
}
