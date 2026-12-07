package groupbuy.ops.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 平台大促和商品报名的 HTTP 协议。 */
public final class CampaignDTO {
    private CampaignDTO() {}

    public record Draft(String name, List<String> mallIds, Instant registrationStart, Instant registrationEnd,
                        Instant startTime, Instant endTime, Integer targetCount, Integer validMinutes, String rules) {}
    public record Detail(long id, String name, List<String> mallIds, Instant registrationStart, Instant registrationEnd,
                         Instant startTime, Instant endTime, Integer targetCount, Integer validMinutes, String rules,
                         String status) {}
    public record Submit(String goodsId, BigDecimal memberPrice) {}
    public record Reject(String reason) {}
    public record Submission(long id, long campaignId, String mallId, String merchantId, String goodsId, BigDecimal memberPrice,
                             String status, String reason, Long activityId, String submitterId) {}
}
