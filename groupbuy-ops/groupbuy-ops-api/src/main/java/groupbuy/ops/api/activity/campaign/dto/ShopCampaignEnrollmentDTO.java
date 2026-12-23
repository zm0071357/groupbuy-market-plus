package groupbuy.ops.api.activity.campaign.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import groupbuy.ops.api.activity.VirtualGroupMinimumDeserializer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 新版单店报名和商城审核接口的请求及响应。 */
public final class ShopCampaignEnrollmentDTO {
    private ShopCampaignEnrollmentDTO() {}

    public record Tier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice,
                       String strategy, BigDecimal amount, BigDecimal threshold,
                       @JsonDeserialize(using = VirtualGroupMinimumDeserializer.class) Integer minimumRealPaidCount) {
        public Tier(int targetCount, BigDecimal memberPrice, BigDecimal leaderPrice,
                    String strategy, BigDecimal amount, BigDecimal threshold) {
            this(targetCount, memberPrice, leaderPrice, strategy, amount, threshold, null);
        }
    }

    public record Submit(Long version, String skuId, String playType, int validMinutes,
                         @Size(max = 10) List<@NotNull @Valid Tier> tiers, BigDecimal skipGroupPrice) {}

    public record Change(@Min(1) long version) {}

    public record Review(@Min(1) long version, @NotNull Boolean approved, @Size(max = 500) String reason) {}

    public record Campaign(String id, String name, String description, String status, Instant enrollStart,
                           Instant enrollEnd, Instant startAt, Instant endAt, List<String> plays,
                           List<String> strategies, int minPeople, int maxPeople, int minMinutes,
                           int maxMinutes, long submittedSkus, String requiredAudienceTagId,
                           List<String> requiredAudienceTagIds, String audienceTagMatchMode, boolean virtualGroupEnabled) {}

    public record Offer(String skuId, String playType, int validMinutes, List<Tier> tiers, BigDecimal skipGroupPrice,
                        BigDecimal originalPrice, String goodsName, Instant submittedAt) {}

    public record Submission(String id, String campaignId, String campaignName, String merchantId, String shopName, String skuId,
                             String goodsName, long version, String status, String reviewStatus, String reason,
                             String reviewReason, String activityId, Instant submittedAt, Instant startAt, Instant endAt,
                             Offer approvedOffer, Offer pendingOffer) {}

    public record Sku(String skuId, String name, String specification, String imageUrl, BigDecimal originalPrice, String status) {}

    public record SkuPage(List<Sku> items, String nextCursor) {}

    public record Page<T>(List<T> items, int page, int size, boolean hasMore) {}
}
