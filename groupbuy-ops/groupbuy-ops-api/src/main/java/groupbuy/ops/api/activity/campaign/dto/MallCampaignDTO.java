package groupbuy.ops.api.activity.campaign.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import groupbuy.ops.api.activity.AudienceTagIdsDeserializer;
import groupbuy.ops.api.activity.CustomerRuleIntegerDeserializer;
import groupbuy.ops.api.activity.VirtualGroupMinimumDeserializer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 商城大促与店铺商品报名入口的数据契约。 */
public final class MallCampaignDTO {
    private MallCampaignDTO() {}

    public record CampaignRequestDTO(String name, String description, Instant enrollStart, Instant enrollEnd,
                                     Instant startAt, Instant endAt, List<String> plays, List<String> strategies,
                                     Integer minPeople, Integer maxPeople, Integer minMinutes, Integer maxMinutes,
                                     @JsonDeserialize(using = CustomerRuleIntegerDeserializer.class) Integer customerNewDays,
                                     @JsonDeserialize(using = CustomerRuleIntegerDeserializer.class) Integer customerMaxCompletedOrders,
                                     String requiredAudienceTagId,
                                     @JsonDeserialize(using = AudienceTagIdsDeserializer.class) List<String> requiredAudienceTagIds,
                                     String audienceTagMatchMode, Boolean virtualGroupEnabled) {}
    public record CampaignResponseDTO(String id, String mallId, String name, String description, Instant enrollStart,
                                      Instant enrollEnd, Instant startAt, Instant endAt, List<String> plays,
                                      List<String> strategies, int minPeople, int maxPeople, int minMinutes,
                                      int maxMinutes, String status, Integer customerNewDays,
                                      Integer customerMaxCompletedOrders, String requiredAudienceTagId,
                                      List<String> requiredAudienceTagIds, String audienceTagMatchMode, boolean virtualGroupEnabled) {}
    /** 商城运营创建或编辑草稿时可选的玩法及优惠方式。 */
    public record CampaignOptionsDTO(List<String> plays, List<String> strategies) {}
    public record TierDTO(int people, String strategy, BigDecimal amount, BigDecimal threshold,
                          @JsonDeserialize(using = VirtualGroupMinimumDeserializer.class) Integer minimumRealPaidCount) {}
    public record OfferRequestDTO(String goodsId, String play, int validMinutes, List<TierDTO> tiers) {}
    public record SubmissionResponseDTO(String id, String shopId, String goodsId, String play, int validMinutes,
                                        List<TierDTO> tiers, String status, String reason, String activityId,
                                        boolean offlinePending) {}
    public record ReviewRequestDTO(Boolean approved, String reason) {}
    public record GrantDTO(String accountId, Boolean canPublish, Boolean canReview) {}
    public record AccessResponseDTO(String mallId, boolean canPublish, boolean canReview, boolean canManageGrants) {}
    public record ProductResponseDTO(String id, String goodsId, String name, BigDecimal originalPrice) {}
}
