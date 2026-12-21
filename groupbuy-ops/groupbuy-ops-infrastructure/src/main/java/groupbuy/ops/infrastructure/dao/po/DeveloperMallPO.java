package groupbuy.ops.infrastructure.dao.po;

import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity.InvitationStatus;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferType;

import java.time.Instant;

/** 开发者商城协作的 Mapper 投影。 */
public final class DeveloperMallPO {
    private DeveloperMallPO() {
    }

    public record Access(long id, String mallId, String mallName, boolean owner, String permissions) {
    }

    public record Member(long id, long accountId, String displayName, boolean owner, String permissions) {
    }

    public record Invitation(long id, String mallId, String mallName, String email, String permissions,
                             Instant expiresAt, InvitationStatus status) {
    }

    public record Transfer(long id, String mallId, String mallName, TransferType type, TransferStatus status,
                           long fromAccountId, long toAccountId, String evidence, String reviewNote, Instant createdAt) {
    }
}
