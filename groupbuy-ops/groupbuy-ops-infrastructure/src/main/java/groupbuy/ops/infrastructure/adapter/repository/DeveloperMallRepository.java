package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallCredentialIssuanceRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Access;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity.InvitationStatus;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Member;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferType;
import groupbuy.ops.infrastructure.dao.IDeveloperMallDao;
import groupbuy.ops.infrastructure.dao.po.DeveloperMallPO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 按商城行锁串行提交相关的成员、邀请与交接变更。 */
@Repository
public class DeveloperMallRepository implements IDeveloperMallRepository {
    @Resource
    private IDeveloperMallDao dao;
    @Resource
    private IDeveloperMallCredentialIssuanceRepository credentialIssuance;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void establishInitialOwner(String mallId, String mallName, long accountId) {
        if (dao.findMall(mallId, true) != null) {
            return;
        }
        requireWrite(dao.insertMall(mallId, mallName, accountId));
        insertMember(mallId, accountId, Set.of());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public <T> T withLockedMall(String mallId, Function<Mall, T> operation) {
        Mall mall = dao.findMall(mallId, true);
        if (mall == null) {
            throw new MerchantException(MerchantErrorCodeEnum.NOT_FOUND);
        }
        credentialIssuance.requireAvailable(mallId);
        return operation.apply(mall);
    }

    @Override
    public long serviceConfigRevision(String mallId) {
        Long revision = dao.serviceConfigRevision(mallId);
        if (revision == null) throw new MerchantException(MerchantErrorCodeEnum.NOT_FOUND);
        return revision;
    }

    @Override
    public void advanceServiceConfigRevision(String mallId, long expected) {
        if (dao.advanceServiceConfigRevision(mallId, expected) != 1) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "商城服务配置已更新，请重新预览");
        }
    }

    @Override
    public Optional<Mall> findMall(String mallId) {
        return Optional.ofNullable(dao.findMall(mallId, false));
    }

    @Override
    public Optional<Member> findMember(String mallId, long accountId) {
        return Optional.ofNullable(dao.findMember(mallId, accountId)).map(DeveloperMallRepository::member);
    }

    @Override
    public List<Access> listAccess(long accountId, long after, int limit) {
        return dao.listAccess(accountId, after, limit).stream()
                .map(row -> new Access(row.id(), row.mallId(), row.mallName(), row.owner(), decode(row.permissions())))
                .toList();
    }

    @Override
    public List<Member> listMembers(String mallId, long after, int limit) {
        return dao.listMembers(mallId, after, limit).stream().map(DeveloperMallRepository::member).toList();
    }

    private void insertMember(String mallId, long accountId, Set<DeveloperMallPermissionEnum> permissions) {
        requireWrite(dao.insertMember(mallId, accountId, encode(permissions)));
    }

    @Override
    public void updateMember(String mallId, long accountId, Set<DeveloperMallPermissionEnum> permissions) {
        var member = findMember(mallId, accountId).orElseThrow(DeveloperMallRepository::conflict);
        if (!member.permissions().equals(permissions)) {
            requireWrite(dao.updateMember(mallId, accountId, encode(permissions)));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeMemberAndCancelTransfer(String mallId, long accountId) {
        requireWrite(dao.removeMember(mallId, accountId));
        dao.cancelMemberTransfers(mallId, accountId);
    }

    @Override
    public Optional<DeveloperMallInvitationEntity> findInvitation(long id) {
        return Optional.ofNullable(dao.findInvitation(id)).map(DeveloperMallRepository::invitation);
    }

    @Override
    public Optional<DeveloperMallInvitationEntity> findPendingInvitation(String mallId, String email) {
        return Optional.ofNullable(dao.findPendingInvitation(mallId, email)).map(DeveloperMallRepository::invitation);
    }

    @Override
    public List<DeveloperMallInvitationEntity> listInvitations(String mallId, String email, Instant now, long after, int limit) {
        return dao.listInvitations(mallId, email, now, after, limit).stream()
                .map(DeveloperMallRepository::invitation).toList();
    }

    @Override
    public DeveloperMallInvitationEntity insertInvitation(Mall mall, String email, Set<DeveloperMallPermissionEnum> permissions,
                                       long issuedBy, Instant expiresAt) {
        var row = new HashMap<String, Object>();
        row.put("mallId", mall.mallId());
        row.put("email", email);
        row.put("permissions", encode(permissions));
        row.put("issuedBy", issuedBy);
        row.put("expiresAt", expiresAt);
        requireWrite(dao.insertInvitation(row));
        return new DeveloperMallInvitationEntity(((Number) row.get("id")).longValue(), mall.mallId(), mall.mallName(), email,
                permissions, expiresAt, InvitationStatus.PENDING);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptInvitation(DeveloperMallInvitationEntity invitation, long accountId) {
        if (findMember(invitation.mallId(), accountId).isEmpty()) {
            insertMember(invitation.mallId(), accountId, invitation.permissions());
        }
        requireWrite(dao.updateInvitation(invitation.id(), invitation.status(), accountId));
    }

    @Override
    public void revokeInvitation(DeveloperMallInvitationEntity invitation) {
        requireWrite(dao.updateInvitation(invitation.id(), invitation.status(), null));
    }

    @Override
    public Optional<DeveloperMallTransferEntity> findTransfer(long id) {
        return Optional.ofNullable(dao.findTransfer(id)).map(DeveloperMallRepository::transfer);
    }

    @Override
    public boolean hasActiveTransfer(String mallId, TransferType type, Long nextOwner) {
        return dao.hasActiveTransfer(mallId, type, nextOwner);
    }

    @Override
    public List<DeveloperMallTransferEntity> listTransfers(String mallId, Long nextOwner, TransferType type, TransferStatus status,
                                        long after, int limit) {
        return dao.listTransfers(mallId, nextOwner, type, status, after, limit).stream()
                .map(DeveloperMallRepository::transfer).toList();
    }

    @Override
    public DeveloperMallTransferEntity insertTransfer(Mall mall, long nextOwner, TransferType type, TransferStatus status, String evidence) {
        var row = new HashMap<String, Object>();
        Instant now = Instant.now();
        row.put("mallId", mall.mallId());
        row.put("fromAccountId", mall.ownerAccountId());
        row.put("toAccountId", nextOwner);
        row.put("type", type);
        row.put("status", status);
        row.put("evidence", evidence);
        row.put("createdAt", now);
        requireWrite(dao.insertTransfer(row));
        return new DeveloperMallTransferEntity(((Number) row.get("id")).longValue(), mall.mallId(), mall.mallName(), type, status,
                mall.ownerAccountId(), nextOwner, evidence, null, now);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeTransfer(DeveloperMallTransferEntity transfer) {
        String mallId = transfer.mallId();
        long previousOwner = transfer.fromAccountId();
        long nextOwner = transfer.toAccountId();
        if (findMember(mallId, nextOwner).isEmpty()) {
            insertMember(mallId, nextOwner, Set.of());
        } else {
            updateMember(mallId, nextOwner, Set.of());
        }
        requireWrite(dao.assignOwner(mallId, previousOwner, nextOwner));
        if (transfer.removesFormerOwner()) {
            requireWrite(dao.removeMember(mallId, previousOwner));
        } else {
            updateMember(mallId, previousOwner, Set.of());
        }
        requireWrite(dao.updateTransfer(transfer.id(), TransferStatus.AWAITING_ACCEPTANCE, transfer.status(), null, null));
        dao.cancelOtherTransfers(mallId, previousOwner, transfer.id());
    }

    @Override
    public void cancelTransfer(DeveloperMallTransferEntity transfer) {
        requireWrite(dao.updateTransfer(transfer.id(), TransferStatus.AWAITING_ACCEPTANCE, transfer.status(), null, null));
    }

    @Override
    public void recordRecoveryReview(DeveloperMallTransferEntity transfer, long reviewerId) {
        requireWrite(dao.updateTransfer(transfer.id(), TransferStatus.PENDING_REVIEW, transfer.status(), reviewerId,
                transfer.reviewNote()));
    }

    private static void requireWrite(int rows) {
        if (rows != 1) {
            throw conflict();
        }
    }

    private static MerchantException conflict() {
        return new MerchantException(MerchantErrorCodeEnum.CONFLICT, "商城成员状态已变化，请刷新后重试");
    }

    private static Member member(DeveloperMallPO.Member row) {
        return new Member(row.id(), row.accountId(), row.displayName(), row.owner(), decode(row.permissions()));
    }

    private static DeveloperMallInvitationEntity invitation(DeveloperMallPO.Invitation row) {
        return new DeveloperMallInvitationEntity(row.id(), row.mallId(), row.mallName(), row.email(), decode(row.permissions()),
                row.expiresAt(), row.status());
    }

    private static DeveloperMallTransferEntity transfer(DeveloperMallPO.Transfer row) {
        return new DeveloperMallTransferEntity(row.id(), row.mallId(), row.mallName(), row.type(), row.status(), row.fromAccountId(),
                row.toAccountId(), row.evidence(), row.reviewNote(), row.createdAt());
    }

    private static Set<DeveloperMallPermissionEnum> decode(String data) {
        return data.isEmpty() ? Set.of() : Arrays.stream(data.split(","))
                .map(DeveloperMallPermissionEnum::valueOf).collect(Collectors.toUnmodifiableSet());
    }

    private static String encode(Set<DeveloperMallPermissionEnum> permissions) {
        return permissions.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }
}
