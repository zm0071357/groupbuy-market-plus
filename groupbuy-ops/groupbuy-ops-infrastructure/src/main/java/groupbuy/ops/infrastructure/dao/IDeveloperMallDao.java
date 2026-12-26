package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity.InvitationStatus;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferType;
import groupbuy.ops.infrastructure.dao.po.DeveloperMallPO.Access;
import groupbuy.ops.infrastructure.dao.po.DeveloperMallPO.Invitation;
import groupbuy.ops.infrastructure.dao.po.DeveloperMallPO.Member;
import groupbuy.ops.infrastructure.dao.po.DeveloperMallPO.Transfer;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 按商城和开发者编号读写开发者成员、邀请与交接记录。 */
public interface IDeveloperMallDao {
    /** 查询指定商城的服务配置版本。 */
    Long serviceConfigRevision(@Param("mallId") String mallId);
    /** 在原版本条件下递增一次。 */
    int advanceServiceConfigRevision(@Param("mallId") String mallId, @Param("expected") long expected);

    Mall findMall(@Param("mallId") String mallId, @Param("lock") boolean lock);
    int insertMall(@Param("mallId") String mallId, @Param("name") String name, @Param("accountId") long accountId);
    Member findMember(@Param("mallId") String mallId, @Param("accountId") long accountId);
    List<Access> listAccess(@Param("accountId") long accountId, @Param("after") long after, @Param("limit") int limit);
    List<Member> listMembers(@Param("mallId") String mallId, @Param("after") long after, @Param("limit") int limit);
    int insertMember(@Param("mallId") String mallId, @Param("accountId") long accountId,
                     @Param("permissions") String permissions);
    int updateMember(@Param("mallId") String mallId, @Param("accountId") long accountId,
                     @Param("permissions") String permissions);
    int removeMember(@Param("mallId") String mallId, @Param("accountId") long accountId);
    int assignOwner(@Param("mallId") String mallId, @Param("previousOwner") long previousOwner,
                    @Param("nextOwner") long nextOwner);
    Invitation findInvitation(@Param("id") long id);
    Invitation findPendingInvitation(@Param("mallId") String mallId, @Param("email") String email);
    List<Invitation> listInvitations(@Param("mallId") String mallId, @Param("email") String email,
                                     @Param("now") Instant now, @Param("after") long after, @Param("limit") int limit);
    int insertInvitation(Map<String, Object> row);
    int updateInvitation(@Param("id") long id, @Param("status") InvitationStatus status,
                         @Param("acceptedBy") Long acceptedBy);
    Transfer findTransfer(@Param("id") long id);
    boolean hasActiveTransfer(@Param("mallId") String mallId, @Param("type") TransferType type,
                              @Param("nextOwner") Long nextOwner);
    List<Transfer> listTransfers(@Param("mallId") String mallId, @Param("nextOwner") Long nextOwner,
                                 @Param("type") TransferType type, @Param("status") TransferStatus status,
                                 @Param("after") long after, @Param("limit") int limit);
    int insertTransfer(Map<String, Object> row);
    int updateTransfer(@Param("id") long id, @Param("expected") TransferStatus expected,
                       @Param("next") TransferStatus next, @Param("reviewerId") Long reviewerId,
                       @Param("reviewNote") String reviewNote);
    int cancelMemberTransfers(@Param("mallId") String mallId, @Param("accountId") long accountId);
    int cancelOtherTransfers(@Param("mallId") String mallId, @Param("previousOwner") long previousOwner,
                             @Param("acceptedId") long acceptedId);
}
