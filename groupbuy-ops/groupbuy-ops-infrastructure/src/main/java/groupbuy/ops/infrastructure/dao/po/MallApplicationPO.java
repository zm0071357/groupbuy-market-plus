package groupbuy.ops.infrastructure.dao.po;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum;

import java.time.Instant;

/** 运营入驻申请的数据库快照。 */
public record MallApplicationPO(long id, String registrationId, String applicantId, String applicantSource, String submissionKey,
                                String submissionFingerprint, String mallId, String name, String callbackUrl,
                                String contactName, String contactInfo, String legalEntity, String website,
                                MallApplicationStatusEnum status,
                                String rejectionReason, long version, Instant createdAt, Instant updatedAt) {
}
