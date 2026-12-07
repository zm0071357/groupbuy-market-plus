package groupbuy.ops.domain.campaign;

import java.math.BigDecimal;

/** 已授权店铺提交的单件商品及其审批和生效结果。 */
public record CampaignSubmission(long id, long campaignId, String mallId, String merchantId, String goodsId,
                                 BigDecimal memberPrice, Status status, String reason, Long activityId,
                                 String submitterId) {
    public enum Status { PENDING, REJECTED, APPROVED, ACTIVE, FAILED, OFFLINE }
}
