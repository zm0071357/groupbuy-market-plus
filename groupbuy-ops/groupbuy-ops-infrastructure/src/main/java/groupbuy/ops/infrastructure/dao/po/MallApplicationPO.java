package groupbuy.ops.infrastructure.dao.po;

import groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum;

import java.time.Instant;

/** 运营入驻申请的数据库快照。 */
public record MallApplicationPO(long id, String registrationId, String applicantId, String submissionKey,
                                String submissionFingerprint, String mallId, String name, String callbackUrl,
                                String contactName, String contactInfo, MallApplicationStatusEnum status,
                                String rejectionReason, boolean commissionPassed, String commissionNote,
                                long version, long callbackVersion, Long commissionCallbackVersion,
                                Long openingCallbackVersion, Instant createdAt, Instant updatedAt) {
}
