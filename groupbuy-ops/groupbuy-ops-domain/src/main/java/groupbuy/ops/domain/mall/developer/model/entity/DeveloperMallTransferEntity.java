package groupbuy.ops.domain.mall.developer.model.entity;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;

import java.time.Instant;

/** 负责人交接，管理正常交接或申诉交接从发起到完成的状态。 */
public record DeveloperMallTransferEntity(long id, String mallId, String mallName, TransferType type,
                                          TransferStatus status, long fromAccountId, long toAccountId,
                                          String evidence, String reviewNote, Instant createdAt) {

    /** 校验当前开发者是原记录中的接任人。 */
    public void requireRecipient(long accountId) {
        if (toAccountId != accountId) {
            throw new MerchantException(MerchantErrorCodeEnum.FORBIDDEN);
        }
    }

    /** 接任确认要求申请仍有效，对已完成的同一接任保留原状态。 */
    public DeveloperMallTransferEntity accept(long accountId, long currentOwner) {
        requireRecipient(accountId);
        if (status == TransferStatus.ACCEPTED && currentOwner == accountId) {
            return this;
        }
        if (status != TransferStatus.AWAITING_ACCEPTANCE || currentOwner != fromAccountId) {
            throw conflict();
        }
        return change(TransferStatus.ACCEPTED, reviewNote);
    }

    /** 现负责人可以撤回待确认的正常交接。 */
    public DeveloperMallTransferEntity cancel(String currentMallId) {
        if (!mallId.equals(currentMallId) || type != TransferType.NORMAL) {
            throw new MerchantException(MerchantErrorCodeEnum.NOT_FOUND);
        }
        if (status == TransferStatus.CANCELED) {
            return this;
        }
        if (status != TransferStatus.AWAITING_ACCEPTANCE) {
            throw conflict();
        }
        return change(TransferStatus.CANCELED, reviewNote);
    }

    /** 申诉核验通过后进入等候接任确认，原负责人已变更时停止审核。 */
    public DeveloperMallTransferEntity review(long currentOwner, boolean approved, String note) {
        requireRecovery();
        if (currentOwner != fromAccountId) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "商城负责人已变更");
        }
        if (status != TransferStatus.PENDING_REVIEW) {
            throw conflict();
        }
        return change(approved ? TransferStatus.AWAITING_ACCEPTANCE : TransferStatus.REJECTED, note);
    }

    /** 审核上下文只接受申诉交接。 */
    public void requireRecovery() {
        if (type != TransferType.RECOVERY) {
            throw new MerchantException(MerchantErrorCodeEnum.NOT_FOUND);
        }
    }

    /** 正常交接仅允许原成员接任。 */
    public boolean requiresExistingMember() {
        return type == TransferType.NORMAL;
    }

    /** 核验申诉完成后移除原负责人在本商城的成员关系。 */
    public boolean removesFormerOwner() {
        return type == TransferType.RECOVERY;
    }

    private DeveloperMallTransferEntity change(TransferStatus next, String note) {
        return new DeveloperMallTransferEntity(id, mallId, mallName, type, next, fromAccountId, toAccountId,
                evidence, note, createdAt);
    }

    private static MerchantException conflict() {
        return new MerchantException(MerchantErrorCodeEnum.CONFLICT, "交接状态已变化，请刷新后重试");
    }

    public enum TransferType {
        NORMAL, RECOVERY
    }

    public enum TransferStatus {
        PENDING_REVIEW, AWAITING_ACCEPTANCE, ACCEPTED, REJECTED, CANCELED
    }
}
