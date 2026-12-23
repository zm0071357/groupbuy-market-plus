package groupbuy.ops.domain.activity.campaign.model.valobj;

import groupbuy.ops.domain.activity.model.valobj.ActivityAudienceRule;
import groupbuy.ops.domain.activity.model.valobj.ActivityCustomerRule;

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
                        int minMinutes, int maxMinutes, Integer customerNewDays, Integer customerMaxCompletedOrders,
                        String requiredAudienceTagId, List<String> requiredAudienceTagIds, String audienceTagMatchMode,
                        boolean virtualGroupEnabled) {

        /** 旧大促规则缺少门槛时，只为老带新玩法补齐默认值。 */
        public Rules {
            var audience = ActivityAudienceRule.of(requiredAudienceTagId, requiredAudienceTagIds, audienceTagMatchMode);
            requiredAudienceTagId = audience.singleTagId();
            requiredAudienceTagIds = audience.tagIds();
            audienceTagMatchMode = audience.matchMode();
            if (plays != null && plays.contains(Play.OLD_BRINGS_NEW)) {
                var rule = ActivityCustomerRule.withDefaults(customerNewDays, customerMaxCompletedOrders);
                customerNewDays = rule.newDays();
                customerMaxCompletedOrders = rule.maxCompletedOrders();
            } else {
                customerNewDays = null;
                customerMaxCompletedOrders = null;
            }
        }

        /** 旧大促未配置虚拟成团时默认关闭。 */
        public Rules(List<Play> plays, List<Strategy> strategies, int minPeople, int maxPeople, int minMinutes, int maxMinutes,
                     Integer customerNewDays, Integer customerMaxCompletedOrders, String requiredAudienceTagId,
                     List<String> requiredAudienceTagIds, String audienceTagMatchMode) {
            this(plays, strategies, minPeople, maxPeople, minMinutes, maxMinutes,
                    customerNewDays, customerMaxCompletedOrders, requiredAudienceTagId,
                    requiredAudienceTagIds, audienceTagMatchMode, false);
        }

        /** 兼容此前的单标签配置。 */
        public Rules(List<Play> plays, List<Strategy> strategies, int minPeople, int maxPeople, int minMinutes, int maxMinutes,
                     Integer customerNewDays, Integer customerMaxCompletedOrders, String requiredAudienceTagId) {
            this(plays, strategies, minPeople, maxPeople, minMinutes, maxMinutes,
                    customerNewDays, customerMaxCompletedOrders, requiredAudienceTagId, null, null);
        }

        /** 兼容不限人群的大促规则。 */
        public Rules(List<Play> plays, List<Strategy> strategies, int minPeople, int maxPeople,
                     int minMinutes, int maxMinutes, Integer customerNewDays, Integer customerMaxCompletedOrders) {
            this(plays, strategies, minPeople, maxPeople, minMinutes, maxMinutes,
                    customerNewDays, customerMaxCompletedOrders, null);
        }

        public Rules(List<Play> plays, List<Strategy> strategies, int minPeople, int maxPeople,
                     int minMinutes, int maxMinutes) {
            this(plays, strategies, minPeople, maxPeople, minMinutes, maxMinutes, null, null);
        }
    }
    public record Draft(String name, String description, Instant enrollStart, Instant enrollEnd,
                        Instant startAt, Instant endAt, Rules rules) {}
    public record Campaign(long id, String mallId, Draft draft, CampaignStatus status) {}
    /** 虚拟成团门槛为空表示该档关闭。 */
    public record Tier(int people, Strategy strategy, BigDecimal amount, BigDecimal threshold, Integer minimumRealPaidCount) {
        public Tier(int people, Strategy strategy, BigDecimal amount, BigDecimal threshold) {
            this(people, strategy, amount, threshold, null);
        }
    }
    public record Offer(String goodsId, Play play, int validMinutes, List<Tier> tiers) {}
    public record Submission(long id, long campaignId, String mallId, long shopId, String merchantId,
                             Offer offer, SubmissionStatus status, String reason, Long activityId,
                             boolean needsOffline) {}
    public record Access(String mallId, boolean canPublish, boolean canReview, boolean canManageGrants) {}
    public record Grant(long accountId, boolean canPublish, boolean canReview) {}
    public record Product(String id, String goodsId, String name, BigDecimal originalPrice) {}
}
