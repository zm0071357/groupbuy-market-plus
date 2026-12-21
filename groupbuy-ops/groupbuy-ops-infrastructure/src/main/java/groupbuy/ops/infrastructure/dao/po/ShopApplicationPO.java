package groupbuy.ops.infrastructure.dao.po;

import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationStatusEnum;

import java.time.Instant;

/** 商铺入驻表的读取结果，首次提交指纹在补交后仍保留。 */
public record ShopApplicationPO(long id, String mallId, String externalShopId, String submissionFingerprint,
                                String shopName, String phone, String email, ShopApplicationStatusEnum status,
                                long version, String rejectionReason, Long shopAccountId, Instant createdAt,
                                Instant updatedAt) {
}
