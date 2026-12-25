package groupbuy.ops.domain.mall.developer.model.entity;

import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;

import java.time.Instant;
import java.util.Set;

/** 商城向指定邮箱发出的邀请，持有授权范围及接受和撤回规则。 */
public record DeveloperMallInvitationEntity(long id, String mallId, String mallName, String email,
                                            Set<DeveloperMallPermissionEnum> permissions, Instant expiresAt,
                                            InvitationStatus status) {
    public DeveloperMallInvitationEntity {
        permissions = Set.copyOf(permissions);
    }

    /** 校验当前账号的已验证邮箱是否为邀请对象。 */
    public void requireRecipient(String verifiedEmail) {
        if (!email.equals(verifiedEmail)) {
            throw new MerchantException(MerchantErrorCodeEnum.FORBIDDEN);
        }
    }

    /** 接受待处理且未到期的邀请。 */
    public DeveloperMallInvitationEntity accept(String verifiedEmail, Instant now) {
        requireRecipient(verifiedEmail);
        if (statusAt(now) != InvitationStatus.PENDING) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "邀请已处理或已过期");
        }
        return changeStatus(InvitationStatus.ACCEPTED);
    }

    /** 撤回待处理邀请，对已处理邀请重复撤回时保留原状态。 */
    public DeveloperMallInvitationEntity revoke() {
        return status == InvitationStatus.PENDING ? changeStatus(InvitationStatus.REVOKED) : this;
    }

    /** 读取指定时刻的展示状态，到期不需数据库写入。 */
    public InvitationStatus statusAt(Instant now) {
        return status == InvitationStatus.PENDING && !expiresAt.isAfter(now) ? InvitationStatus.EXPIRED : status;
    }

    /** 返回查询时刻的状态快照，用于负责人查看邀请历史。 */
    public DeveloperMallInvitationEntity snapshotAt(Instant now) {
        return changeStatus(statusAt(now));
    }

    private DeveloperMallInvitationEntity changeStatus(InvitationStatus next) {
        return new DeveloperMallInvitationEntity(id, mallId, mallName, email, permissions, expiresAt, next);
    }

    public enum InvitationStatus {
        PENDING, ACCEPTED, REVOKED, EXPIRED
    }
}
