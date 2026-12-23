package groupbuy.ops.domain.activity.campaign.model.valobj;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 新版单店工作区的大促报名与固定价格快照。 */
public final class ShopCampaignEnrollmentModels {
    private ShopCampaignEnrollmentModels() {}

    /** SKU 报名及开场状态，待复审不覆盖已批准状态。 */
    public enum Status {
        PENDING, APPROVED, REJECTED, AUDIT_TIMEOUT, WITHDRAWN, WAITING_VERIFICATION,
        ACTIVE, NOT_EFFECTIVE, ENDING, OFFLINE, ENDED
    }

    /** 最近一次提交的审核结果。 */
    public enum ReviewStatus { NONE, PENDING, APPROVED, REJECTED, TIMEOUT }

    /** 一档最终价格及选择试算时的策略参数。 */
    public record PriceTier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice,
                            String strategy, BigDecimal amount, BigDecimal threshold, Integer minimumRealPaidCount) {
        public PriceTier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice,
                         String strategy, BigDecimal amount, BigDecimal threshold) {
            this(targetCount, memberPrice, leaderPrice, strategy, amount, threshold, null);
        }
    }

    /** 一个 SKU 的完整报价。 */
    public record EnrollmentInput(String skuId, String playType, int validMinutes, List<PriceTier> tiers,
                                  BigDecimal skipGroupPrice) {}

    /** 提交时商品信息及原价，审核和开场均按此快照执行。 */
    public record PriceSnapshot(EnrollmentInput offer, BigDecimal originalPrice, String goodsName, Instant submittedAt) {}

    /** 报名持有两份版本，活动编号只在核心确认生效后写入。 */
    public record Enrollment(long id, long campaignId, String mallId, String merchantId, String externalShopId,
                             String shopName, String skuId, String goodsName, Instant startAt, Instant endAt,
                             long version, Status status, ReviewStatus reviewStatus, PriceSnapshot approved,
                             PriceSnapshot pending, String reason, String reviewReason, String publicationId,
                             String activityId, Instant nextAttemptAt, Instant submittedAt, String campaignName) {

        /** 修改待审核报价，保留已批准的完整方案及排期。 */
        public Enrollment propose(PriceSnapshot proposal, Instant now) {
            PriceSnapshot currentApproval = status == Status.APPROVED ? approved : null;
            return new Enrollment(id, campaignId, mallId, merchantId, externalShopId, shopName, skuId,
                    currentApproval == null ? proposal.goodsName() : currentApproval.goodsName(), startAt, endAt,
                    version + 1, currentApproval == null ? Status.PENDING : Status.APPROVED,
                    ReviewStatus.PENDING, currentApproval, proposal, null, null,
                    currentApproval == null ? null : publicationId, null, startAt, now, campaignName);
        }

        /** 在提交版本未变化时，以待审方案替换现有批准方案。 */
        public Enrollment approve(String attemptId, Instant now) {
            return new Enrollment(id, campaignId, mallId, merchantId, externalShopId, shopName, skuId,
                    pending.goodsName(), startAt, endAt, version + 1, Status.APPROVED, ReviewStatus.APPROVED,
                    pending, null, null, null, attemptId, null, startAt, submittedAt, campaignName);
        }

        /** 初审失败阻止开场，复审失败仍保留原方案。 */
        public Enrollment reject(String explanation) {
            return replace(approved == null ? Status.REJECTED : Status.APPROVED, ReviewStatus.REJECTED,
                    explanation, reason, activityId, nextAttemptAt);
        }

        /** 开场时自动结束未完成的审核或复审。 */
        public Enrollment timeout() {
            return replace(approved == null ? Status.AUDIT_TIMEOUT : status, ReviewStatus.TIMEOUT,
                    "开场前未完成审核", reason, activityId, nextAttemptAt);
        }

        /** 按核心确认和商品复核结果推进状态或安排重试。 */
        public Enrollment move(Status target, String detail, String coreId, Instant next) {
            return replace(target, reviewStatus, reviewReason, detail, coreId, next);
        }

        /** 记录平台下架决定，并终止待复审方案的审核资格。 */
        public Enrollment beginPlatformTakedown(String explanation) {
            if (reviewStatus == ReviewStatus.PENDING) {
                return replace(Status.ENDING, ReviewStatus.REJECTED, explanation, explanation, activityId, null);
            }
            return move(Status.ENDING, explanation, activityId, null);
        }

        /** 解除排期，并取消尚未处理的改价。 */
        public Enrollment withdraw() {
            return new Enrollment(id, campaignId, mallId, merchantId, externalShopId, shopName, skuId, goodsName,
                    startAt, endAt, version + 1, Status.WITHDRAWN, ReviewStatus.NONE, approved, null,
                    "商品报名已撤回", null, publicationId, activityId, null, submittedAt, campaignName);
        }

        private Enrollment replace(Status target, ReviewStatus review, String reviewNote, String note,
                                  String coreId, Instant next) {
            return new Enrollment(id, campaignId, mallId, merchantId, externalShopId, shopName, skuId,
                    goodsName, startAt, endAt, version + 1, target, review, approved, pending,
                    note, reviewNote, publicationId, coreId, next, submittedAt, campaignName);
        }
    }

    /** 商城已发布的大促及团队已经申报的商品数。 */
    public record CampaignCard(CampaignModels.Campaign campaign, long submittedSkus) {}

    /** 稳定排序的分页结果。 */
    public record Page<T>(List<T> items, int page, int size, boolean hasMore) {}
}
