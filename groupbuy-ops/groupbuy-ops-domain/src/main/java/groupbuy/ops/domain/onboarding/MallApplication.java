package groupbuy.ops.domain.onboarding;

import java.time.Instant;

/** 商城入驻申请，申请人标识来自商家服务，登记标识用于核心服务重放。 */
public record MallApplication(long id, String registrationId, String applicantId, String mallId, String name,
                              String callbackUrl, String contactName, String contactInfo, Status status,
                              String rejectionReason, boolean commissionPassed, String commissionNote,
                              Instant createdAt, Instant updatedAt) {

    /** 一期申请状态，待开通状态包含联调阶段。 */
    public enum Status {
        PENDING_REVIEW, REJECTED, PENDING_OPEN, OPENED
    }

    /** 保留申请资料并更新审核或联调结果。 */
    public MallApplication transition(Status next, String reason, boolean passed, String note, Instant now) {
        return new MallApplication(id, registrationId, applicantId, mallId, name, callbackUrl, contactName,
                contactInfo, next, reason, passed, note, createdAt, now);
    }
}
