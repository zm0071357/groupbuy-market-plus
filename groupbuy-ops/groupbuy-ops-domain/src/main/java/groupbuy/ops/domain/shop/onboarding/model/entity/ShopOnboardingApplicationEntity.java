package groupbuy.ops.domain.shop.onboarding.model.entity;

import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationDetailsVO;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationStatusEnum;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** 维护同一商城店铺的申请资料、审核状态和版本。 */
@Getter
@AllArgsConstructor
public final class ShopOnboardingApplicationEntity {
    private final long applicationId;
    private final String mallId;
    private final String externalShopId;
    private ShopApplicationDetailsVO details;
    private ShopApplicationStatusEnum status;
    private long version;
    private String rejectionReason;
    private Long shopAccountId;
    private final Instant createdAt;
    private Instant updatedAt;

    /** 商城补交当前版本的已驳回申请，沿用店铺和申请编号。 */
    public void resubmit(long expectedVersion, ShopApplicationDetailsVO newDetails) {
        requireVersion(expectedVersion, ShopApplicationStatusEnum.REJECTED);
        details = newDetails;
        rejectionReason = null;
        transitionTo(ShopApplicationStatusEnum.PENDING_REVIEW);
    }

    /** 检查当前版本仍可审核，通过时在开户前后分别使用。 */
    public void requirePendingReview(long expectedVersion) {
        requireVersion(expectedVersion, ShopApplicationStatusEnum.PENDING_REVIEW);
    }

    /** 审核通过后绑定本次开户写入的经营账号。 */
    public void confirmOpening(long expectedVersion, long accountId) {
        requirePendingReview(expectedVersion);
        shopAccountId = accountId;
        transitionTo(ShopApplicationStatusEnum.OPENED);
    }

    /** 记录本次审核驳回，可公开原因随状态反馈给所属商城。 */
    public void reject(long expectedVersion, String reason) {
        requirePendingReview(expectedVersion);
        if (reason == null || reason.isBlank() || reason.length() > 500 || reason.indexOf(0) >= 0) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请填写有效的驳回原因");
        }
        rejectionReason = reason.strip();
        transitionTo(ShopApplicationStatusEnum.REJECTED);
    }

    private void requireVersion(long expectedVersion, ShopApplicationStatusEnum requiredStatus) {
        if (expectedVersion < 0) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        if (status != requiredStatus || version != expectedVersion) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "申请状态或版本已变更，请刷新后重试");
        }
    }

    private void transitionTo(ShopApplicationStatusEnum nextStatus) {
        status = nextStatus;
        version++;
        updatedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
