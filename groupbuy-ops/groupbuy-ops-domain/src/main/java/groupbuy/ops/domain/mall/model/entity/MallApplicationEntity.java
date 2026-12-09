package groupbuy.ops.domain.mall.model.entity;

import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import static groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum.OPENED;
import static groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum.PENDING_OPEN;
import static groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum.PENDING_REVIEW;
import static groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum.REJECTED;

/** 管理一份商城入驻申请的身份、资料版本、联调结果及开通状态。 */
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PRIVATE, force = true)
public class MallApplicationEntity {
    private final long id;
    private final String registrationId;
    private final String applicantId;
    private final String submissionKey;
    private final String submissionFingerprint;
    private String mallId;
    private MallApplicationDetailsVO details;
    private MallApplicationStatusEnum status;
    private String rejectionReason;
    private boolean commissionPassed;
    private String commissionNote;
    private long version;
    private long callbackVersion;
    private Long commissionCallbackVersion;
    private Long openingCallbackVersion;
    private final Instant createdAt;
    private Instant updatedAt;

    /** 创建尚未审核的申请，由仓储分配显示编号。 */
    public static MallApplicationEntity submit(String applicantId, String key, MallApplicationDetailsVO details) {
        Instant now = Instant.now();
        return MallApplicationEntity.builder()
                .registrationId(UUID.randomUUID().toString())
                .applicantId(applicantId)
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
        if (!details.callbackUrl().equals(revised.callbackUrl())) {
            callbackVersion++;
        }
        details = revised;
        status = PENDING_REVIEW;
        rejectionReason = null;
        resetCommission();
        advance();
    }

    /** 审核通过自动分配商城编号。历史申请保留已有编号。 */
    public void approve(long expectedVersion) {
        requireVersion(expectedVersion);
        requireStatus(PENDING_REVIEW);
        if (mallId == null) {
            // 保留登记 UUID 的全部十六进制字符，满足核心商城编号的 32 字符格式约束。
            mallId = registrationId.replace("-", "");
        }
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

    /** 待开通期间可修改回调地址，地址实际变化时旧联调结果失效。 */
    public boolean updateCallback(long expectedVersion, String callbackUrl) {
        requireVersion(expectedVersion);
        requireEditableOpening();
        String address = MallApplicationDetailsVO.validateCallback(callbackUrl);
        if (details.callbackUrl().equals(address)) {
            return false;
        }
        details = new MallApplicationDetailsVO(details.name(), address, details.contactName(), details.contactInfo());
        callbackVersion++;
        resetCommission();
        advance();
        return true;
    }

    /** 记录对当前回调地址版本的联调验证。 */
    public void commission(long expectedVersion, boolean passed, String note) {
        requireVersion(expectedVersion);
        requireEditableOpening();
        commissionNote = MallApplicationDetailsVO.requiredText(note, 500, "请填写不超过 500 字的联调记录");
        commissionPassed = passed;
        commissionCallbackVersion = callbackVersion;
        advance();
    }

    /** 冻结当前联调版本。已冻结申请重试时使用同一份资料。 */
    public boolean freezeOpening(long expectedVersion) {
        requireVersion(expectedVersion);
        requireStatus(PENDING_OPEN);
        if (!commissionPassed || !Objects.equals(commissionCallbackVersion, callbackVersion)) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "当前回调地址联调通过后才可开通商城");
        }
        if (isOpeningPending()) {
            return false;
        }
        openingCallbackVersion = callbackVersion;
        advance();
        return true;
    }

    /** 核心确认已登记并启用后提交开通状态。 */
    public void confirmOpening(long frozenVersion) {
        requireVersion(frozenVersion);
        if (!isOpeningPending() || !Objects.equals(openingCallbackVersion, callbackVersion)) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "开通资料已变更，请刷新后重试");
        }
        status = OPENED;
        advance();
    }

    /** 判断申请是否在等待开通结果。 */
    public boolean isOpeningPending() {
        return status == PENDING_OPEN && openingCallbackVersion != null;
    }

    private void requireEditableOpening() {
        requireStatus(PENDING_OPEN);
        if (isOpeningPending()) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "开通结果待确认，暂无法修改回调地址或联调结果");
        }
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

    private void resetCommission() {
        commissionPassed = false;
        commissionNote = null;
        commissionCallbackVersion = null;
    }

    private void advance() {
        version++;
        updatedAt = Instant.now();
    }
}
