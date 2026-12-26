package groupbuy.ops.domain.mall.developer.adapter.repository;

import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Access;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Member;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** 开发者与商城的成员关系及原子操作。 */
public interface IDeveloperMallRepository {
    /** 在商城锁内取得当前服务配置版本，凭证轮换也会推进版本。 */
    long serviceConfigRevision(String mallId);

    /** 仅当预期版本仍有效才推进，冲突时使整笔事务回滚。 */
    void advanceServiceConfigRevision(String mallId, long expected);

    void establishInitialOwner(String mallId, String mallName, long accountId);

    <T> T withLockedMall(String mallId, Function<Mall, T> operation);

    Optional<Mall> findMall(String mallId);
    Optional<Member> findMember(String mallId, long accountId);
    List<Access> listAccess(long accountId, long after, int limit);
    List<Member> listMembers(String mallId, long after, int limit);

    void updateMember(String mallId, long accountId, Set<DeveloperMallPermissionEnum> permissions);
    /** 移除普通成员并取消尚待其确认的正常交接。 */
    void removeMemberAndCancelTransfer(String mallId, long accountId);

    Optional<DeveloperMallInvitationEntity> findInvitation(long id);
    Optional<DeveloperMallInvitationEntity> findPendingInvitation(String mallId, String email);
    List<DeveloperMallInvitationEntity> listInvitations(String mallId, String email, Instant now, long after, int limit);
    DeveloperMallInvitationEntity insertInvitation(Mall mall, String email, Set<DeveloperMallPermissionEnum> permissions,
                                long issuedBy, Instant expiresAt);
    /** 原子写入受邀成员关系并核销邀请。 */
    void acceptInvitation(DeveloperMallInvitationEntity invitation, long accountId);
    void revokeInvitation(DeveloperMallInvitationEntity invitation);

    Optional<DeveloperMallTransferEntity> findTransfer(long id);
    boolean hasActiveTransfer(String mallId, TransferType type, Long nextOwner);
    List<DeveloperMallTransferEntity> listTransfers(String mallId, Long nextOwner, TransferType type, TransferStatus status,
                                 long after, int limit);
    DeveloperMallTransferEntity insertTransfer(Mall mall, long nextOwner, TransferType type, TransferStatus status, String evidence);
    /** 原子变更负责人、成员和交接记录。 */
    void completeTransfer(DeveloperMallTransferEntity transfer);
    void cancelTransfer(DeveloperMallTransferEntity transfer);
    void recordRecoveryReview(DeveloperMallTransferEntity transfer, long reviewerId);
}
