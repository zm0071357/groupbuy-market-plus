package groupbuy.ops.infrastructure.gateway.dto;

/** 商城查单及对账所需的商铺审核事件。 */
public record ShopReviewCallbackDTO(String eventId, String eventType, long applicationId, long version, String mallId,
                                    String externalShopId, Long shopAccountId, String status, String rejectionReason,
                                    String occurredAt) {
}
