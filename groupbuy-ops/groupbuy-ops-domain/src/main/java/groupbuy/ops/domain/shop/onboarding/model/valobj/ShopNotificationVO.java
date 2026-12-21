package groupbuy.ops.domain.shop.onboarding.model.valobj;

import java.time.Instant;

/** 一条独立可重试的商铺审核通知。 */
public record ShopNotificationVO(long id, String eventId, long applicationId, long applicationVersion, String mallId,
                                 String externalShopId, Long shopAccountId, String shopName, String email,
                                 String result, String rejectionReason, ShopNotificationChannelEnum channel,
                                 int attempts, Instant occurredAt) {
}
