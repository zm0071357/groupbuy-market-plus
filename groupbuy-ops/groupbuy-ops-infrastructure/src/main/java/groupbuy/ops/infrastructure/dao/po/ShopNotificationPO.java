package groupbuy.ops.infrastructure.dao.po;

import java.time.Instant;

/** 商铺审核任务的持久化投影。 */
public record ShopNotificationPO(long id, String eventId, long applicationId, long applicationVersion, String mallId,
                                 String externalShopId, Long shopAccountId, String shopName, String email,
                                 String result, String rejectionReason, String channel, int attempts,
                                 Instant occurredAt) {
}
