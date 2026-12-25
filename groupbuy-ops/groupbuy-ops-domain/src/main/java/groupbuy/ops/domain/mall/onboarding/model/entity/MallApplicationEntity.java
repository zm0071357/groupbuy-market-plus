package groupbuy.ops.domain.mall.onboarding.model.entity;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationActorVO;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import static groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum.OPENED;
import static groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum.PENDING_OPEN;
import static groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum.PENDING_REVIEW;
import static groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum.REJECTED;

/** 管理商城申请身份、审核版本与登记状态。 */
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PRIVATE, force = true)
public class MallApplicationEntity {
    private final long id;
    private final String registrationId;
    private final String applicantId;
    private final String applicantSource;
    private final String submissionKey;
    private final String submissionFingerprint;
    private String mallId;
    private MallApplicationDetailsVO details;
    private MallApplicationStatusEnum status;
    private String rejectionReason;
    private long version;
    private final Instant createdAt;
    private Instant updatedAt;

    /** 创建尚未审核的申请，由仓储分配显示编号。 */
    public static MallApplicationEntity submit(MallApplicationActorVO applicant, String key, MallApplicationDetailsVO details) {
        Instant now = Instant.now();
        return MallApplicationEntity.builder()
                .registrationId(UUID.randomUUID().toString())
                .applicantId(applicant.id())
                .applicantSource(applicant.source().name())
                .submissionKey(key)
                .submissionFingerprint(details.fingerprint())
                .details(details)
                .status(PENDING_REVIEW)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    /** 重放同一首次提交，禁止一次幂等键对应不同资料。 */
    public void requireSameSubmission(MallApplicationDetailsVO supplied) {
        if (!Objects.equals(submissionFingerprint, supplied.fingerprint())) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "同一提交编号对应的商城资料已变化");
        }
    }

    /** 仅被驳回的申请可补交，保留申请编号、商城编号及核心登记标识。 */
    public void resubmit(long expectedVersion, MallApplicationDetailsVO revised) {
        requireVersion(expectedVersion);
        requireStatus(REJECTED);
        details = revised;
        status = PENDING_REVIEW;
        rejectionReason = null;
        advance();
    }

    /** 审核通过进入待登记，新商城编号由核心登记时分配。 */
    public void approve(long expectedVersion) {
        requireVersion(expectedVersion);
        requireStatus(PENDING_REVIEW);
        status = PENDING_OPEN;
        advance();
    }

    /** 驳回待审核申请并保存申请人可见的原因。 */
    public void reject(long expectedVersion, String reason) {
        requireVersion(expectedVersion);
        requireStatus(PENDING_REVIEW);
        rejectionReason = MallApplicationDetailsVO.requiredText(reason, 500, "请填写不超过 500 字的驳回原因");
        status = REJECTED;
        advance();
    }

    /** 待登记申请按最新版本重试，沿用原核心登记标识。 */
    public void requireActivation(long expectedVersion) {
        requireVersion(expectedVersion);
        requireStatus(PENDING_OPEN);
    }

    /** 核心确认已登记并启用后，保存商城编号并更新申请状态。 */
    public void confirmActivation(long expectedVersion, String registeredMallId) {
        requireActivation(expectedVersion);
        if (registeredMallId == null || (mallId != null && !mallId.equals(registeredMallId))) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        mallId = registeredMallId;
        status = OPENED;
        advance();
    }

    /** 判断审批已通过、等待核心登记的状态。 */
    public boolean isOpeningPending() {
        return status == PENDING_OPEN;
    }

    private void requireStatus(MallApplicationStatusEnum required) {
        if (status != required) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "当前申请状态无法执行此操作");
        }
    }

    private void requireVersion(long expected) {
        if (version != expected) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "申请资料已变更，请刷新后重试");
        }
    }

    private void advance() {
        version++;
        updatedAt = Instant.now();
    }
}
