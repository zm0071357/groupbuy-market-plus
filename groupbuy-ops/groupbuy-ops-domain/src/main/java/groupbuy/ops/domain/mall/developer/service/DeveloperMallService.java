package groupbuy.ops.domain.mall.developer.service;

import groupbuy.ops.domain.account.merchant.service.AccountPolicy;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Access;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity.InvitationStatus;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Member;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferType;
import groupbuy.ops.domain.account.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToLongFunction;

import static groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus.AWAITING_ACCEPTANCE;
import static groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus.PENDING_REVIEW;
import static groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum.MERCHANT;

/** 按商城授权管理开发者成员、邮箱邀请、负责人交接和申诉。 */
@Service
public class DeveloperMallService {
    private static final Duration INVITATION_VALIDITY = Duration.ofHours(72);

    @Resource
    private IDeveloperMallRepository malls;
    @Resource
    private IPlatformLoginRepository identities;

    /** 审核登记最终写回时建立首任负责人，与申请状态共用事务。 */
    public void establishInitialOwner(String mallId, String mallName, long applicantId) {
        malls.establishInitialOwner(mallId, mallName, applicantId);
    }

    /** 对跨用例的配置、日志和凭证操作检查该商城内的实时授权。 */
    public void requirePermission(String mallId, long accountId, DeveloperMallPermissionEnum permission) {
        requireMember(validMallId(mallId), accountId).require(permission);
    }

    /** 返回当前开发者有成员关系的商城。 */
    public Page<Access> listAccess(long accountId, long after, int limit) {
        return page(malls.listAccess(accountId, after, fetchSize(after, limit)), limit, Access::id);
    }

    /** 仅向商城成员返回该商城的开发者访问权限。 */
    public Access detail(long accountId, String mallId) {
        var member = requireMember(validMallId(mallId), accountId);
        var mall = malls.findMall(mallId).orElseThrow(DeveloperMallService::forbidden);
        return new Access(member.id(), mallId, mall.mallName(), member.owner(), member.permissions());
    }

    /** 负责人查询商城内的成员和已授权限。 */
    public Page<Member> members(long actor, String mallId, long after, int limit) {
        requireOwner(actor, mallId);
        return page(malls.listMembers(mallId, after, fetchSize(after, limit)), limit, Member::id);
    }

    /** 替换普通成员权限，空集合表示仅保留商城成员身份。 */
    public void updateMember(long actor, String mallId, long memberId, List<String> requested) {
        var permissions = permissions(requested);
        malls.withLockedMall(validMallId(mallId), mall -> {
            mall.requireOwner(actor);
            requireOrdinaryMember(mall, memberId);
            malls.updateMember(mallId, memberId, permissions);
            return null;
        });
    }

    /** 移除普通成员身份，未完成的正常接任将无法确认。 */
    public void removeMember(long actor, String mallId, long memberId) {
        malls.withLockedMall(validMallId(mallId), mall -> {
            mall.requireOwner(actor);
            requireOrdinaryMember(mall, memberId);
            malls.removeMemberAndCancelTransfer(mallId, memberId);
            return null;
        });
    }

    /** 创建 72 小时有效的邮箱邀请。重复发送同一邀请时保留原到期时间。 */
    public DeveloperMallInvitationEntity invite(long actor, String mallId, String emailInput, List<String> requested) {
        var email = AccountPolicy.normalizeEmail(emailInput);
        var permissions = permissions(requested);
        return malls.withLockedMall(validMallId(mallId), mall -> {
            mall.requireOwner(actor);
            var account = identities.findByEmail(email).filter(identity -> identity.accountType() == MERCHANT);
            if (account.isPresent() && malls.findMember(mallId, account.get().accountId()).isPresent()) {
                throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "该开发者已经是商城成员");
            }
            Instant now = Instant.now();
            var previous = malls.findPendingInvitation(mallId, email);
            if (previous.isPresent()) {
                var invite = previous.get();
                if (invite.statusAt(now) == InvitationStatus.PENDING && invite.permissions().equals(permissions)) {
                    return invite;
                }
                malls.revokeInvitation(invite.revoke());
            }
            return malls.insertInvitation(mall, email, permissions, actor, now.plus(INVITATION_VALIDITY));
        });
    }

    /** 已验证邮箱只能读取发给本人的有效邀请。 */
    public Page<DeveloperMallInvitationEntity> receivedInvitations(long actor, long after, int limit) {
        String email = verifiedEmail(actor);
        return page(malls.listInvitations(null, email, Instant.now(), after, fetchSize(after, limit)),
                limit, DeveloperMallInvitationEntity::id);
    }

    /** 负责人查看本商城的邀请以及每条邀请的处理状态。 */
    public Page<DeveloperMallInvitationEntity> issuedInvitations(long actor, String mallId, long after, int limit) {
        requireOwner(actor, mallId);
        Instant now = Instant.now();
        return page(malls.listInvitations(mallId, null, now, after, fetchSize(after, limit)).stream()
                        .map(invite -> invite.snapshotAt(now)).toList(),
                limit, DeveloperMallInvitationEntity::id);
    }

    /** 撤回本商城尚未接受的邀请。 */
    public void revokeInvitation(long actor, String mallId, long id) {
        malls.withLockedMall(validMallId(mallId), mall -> {
            mall.requireOwner(actor);
            var invite = invitation(id);
            if (!mallId.equals(invite.mallId())) {
                throw notFound();
            }
            var revoked = invite.revoke();
            if (revoked.status() != invite.status()) {
                malls.revokeInvitation(revoked);
            }
            return null;
        });
    }

    /** 现负责人向本商城普通成员发起正常交接。 */
    public DeveloperMallTransferEntity startTransfer(long actor, String mallId, long nextOwner) {
        return malls.withLockedMall(validMallId(mallId), mall -> {
            mall.requireOwner(actor);
            requireOrdinaryMember(mall, nextOwner);
            if (malls.hasActiveTransfer(mallId, TransferType.NORMAL, null)) {
                throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "已有待确认的负责人交接");
            }
            return malls.insertTransfer(mall, nextOwner, TransferType.NORMAL, AWAITING_ACCEPTANCE, null);
        });
    }

    /** 现负责人撤回未完成的正常交接。 */
    public void cancelTransfer(long actor, String mallId, long id) {
        malls.withLockedMall(validMallId(mallId), mall -> {
            mall.requireOwner(actor);
            var current = transfer(id);
            var canceled = current.cancel(mallId);
            if (canceled.status() != current.status()) {
                malls.cancelTransfer(canceled);
            }
            return null;
        });
    }

    /** 接任人查看待本人确认的交接。 */
    public Page<DeveloperMallTransferEntity> receivedTransfers(long actor, long after, int limit) {
        return transferPage(null, actor, null, AWAITING_ACCEPTANCE, after, limit);
    }

    /** 负责人查看本商城正常交接记录。 */
    public Page<DeveloperMallTransferEntity> issuedTransfers(long actor, String mallId, long after, int limit) {
        requireOwner(actor, mallId);
        return transferPage(mallId, null, TransferType.NORMAL, null, after, limit);
    }

    /** 负责人无法交接时由接任开发者提交商城归属证明。 */
    public DeveloperMallTransferEntity applyForRecovery(long actor, String mallId, String evidence) {
        String proof = requiredText(evidence, 1000);
        return malls.withLockedMall(validMallId(mallId), mall -> {
            if (mall.ownerAccountId() == actor) {
                throw forbidden();
            }
            if (malls.hasActiveTransfer(mallId, TransferType.RECOVERY, actor)) {
                throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "已有办理中的申诉");
            }
            return malls.insertTransfer(mall, actor, TransferType.RECOVERY, PENDING_REVIEW, proof);
        });
    }

    /** 开发者跟踪自己发起的申诉。 */
    public Page<DeveloperMallTransferEntity> ownRecoveryRequests(long actor, long after, int limit) {
        return transferPage(null, actor, TransferType.RECOVERY, null, after, limit);
    }

    /** 按状态返回商城归属申诉，入口根据运营职责限定可见范围。 */
    public Page<DeveloperMallTransferEntity> recoveryRequests(TransferStatus status, long after, int limit) {
        return transferPage(null, null, TransferType.RECOVERY, status, after, limit);
    }

    /** 记录申诉核验结果，确权后仍须接任人确认。 */
    public void reviewRecovery(long reviewerId, long id, boolean approved, String reason) {
        String note = requiredText(reason, 500);
        var initial = transfer(id);
        initial.requireRecovery();
        malls.withLockedMall(initial.mallId(), mall -> {
            var reviewed = transfer(id).review(mall.ownerAccountId(), approved, note);
            malls.recordRecoveryReview(reviewed, reviewerId);
            return null;
        });
    }

    private Page<DeveloperMallTransferEntity> transferPage(String mallId, Long actor, TransferType type, TransferStatus status,
                                        long after, int limit) {
        return page(malls.listTransfers(mallId, actor, type, status, after, fetchSize(after, limit)), limit, DeveloperMallTransferEntity::id);
    }

    private void requireOwner(long actor, String mallId) {
        malls.findMall(validMallId(mallId)).orElseThrow(DeveloperMallService::forbidden).requireOwner(actor);
    }

    private Member requireMember(String mallId, long actor) {
        return malls.findMember(mallId, actor).orElseThrow(DeveloperMallService::forbidden);
    }

    /** 正常交接和日常成员管理仅允许指定当前普通成员。 */
    public void requireOrdinaryMember(Mall mall, long memberId) {
        if (requireMember(mall.mallId(), memberId).owner()) {
            throw new MerchantException(MerchantErrorCodeEnum.CONFLICT, "该操作仅适用于普通成员");
        }
    }

    private DeveloperMallInvitationEntity invitation(long id) {
        return malls.findInvitation(id).orElseThrow(DeveloperMallService::notFound);
    }

    private DeveloperMallTransferEntity transfer(long id) {
        return malls.findTransfer(id).orElseThrow(DeveloperMallService::notFound);
    }

    /** 读取开发者账号已验证的邮箱，用于核对邀请归属。 */
    public String verifiedEmail(long actor) {
        return identities.findByAccount(MERCHANT, actor).map(identity -> identity.verifiedEmail())
                .orElseThrow(DeveloperMallService::forbidden);
    }

    private static String validMallId(String id) {
        if (id == null || !id.matches("[a-z0-9][a-z0-9_-]{0,31}")) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "商城编号不正确");
        }
        return id;
    }

    private static String requiredText(String value, int max) {
        if (value == null || value.isBlank() || value.strip().length() > max || value.indexOf(0) >= 0) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
        }
        return value.strip();
    }

    private static Set<DeveloperMallPermissionEnum> permissions(List<String> requested) {
        if (requested == null || requested.size() > DeveloperMallPermissionEnum.values().length
                || requested.stream().anyMatch(Objects::isNull)) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
        }
        Set<DeveloperMallPermissionEnum> permissions = EnumSet.noneOf(DeveloperMallPermissionEnum.class);
        try {
            requested.forEach(permission -> permissions.add(DeveloperMallPermissionEnum.valueOf(permission)));
        } catch (IllegalArgumentException invalid) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "包含未定义的商城权限");
        }
        return Set.copyOf(permissions);
    }

    private static int fetchSize(long after, int limit) {
        if (after < 0 || limit < 1 || limit > 100) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
        }
        return limit + 1;
    }

    private static <T> Page<T> page(List<T> rows, int limit, ToLongFunction<T> id) {
        if (rows.size() > limit) {
            return new Page<>(List.copyOf(rows.subList(0, limit)), id.applyAsLong(rows.get(limit - 1)));
        }
        return new Page<>(List.copyOf(rows), null);
    }

    private static MerchantException forbidden() {
        return new MerchantException(MerchantErrorCodeEnum.FORBIDDEN);
    }

    private static MerchantException notFound() {
        return new MerchantException(MerchantErrorCodeEnum.NOT_FOUND);
    }

    public record Page<T>(List<T> items, Long nextAfter) {
    }
}
