package groupbuy.ops.domain.mall.developer.model.valobj;

import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity.InvitationStatus;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Member;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferType;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CREDENTIAL;
import static org.junit.jupiter.api.Assertions.*;

class DeveloperMallVOTest {
    private static final Instant DEADLINE = Instant.parse("2026-04-15T10:00:00Z");

    @Test
    void invitationRequiresTheInvitedMailboxAndExpiresAtItsDeadline() {
        var invitation = new DeveloperMallInvitationEntity(5, "mall1", "商城甲", "partner@example.com", Set.of(CREDENTIAL),
                DEADLINE, InvitationStatus.PENDING);
        assertEquals(InvitationStatus.ACCEPTED, invitation.accept("partner@example.com", DEADLINE.minusMillis(1)).status());
        assertEquals(InvitationStatus.REVOKED, invitation.revoke().status());
        assertEquals(InvitationStatus.PENDING, invitation.status());
        assertRejected(MerchantErrorCodeEnum.FORBIDDEN,
                () -> invitation.accept("other@example.com", DEADLINE.minusMillis(1)));
        assertRejected(MerchantErrorCodeEnum.CONFLICT,
                () -> invitation.accept("partner@example.com", DEADLINE));
        assertEquals(InvitationStatus.EXPIRED, invitation.statusAt(DEADLINE));
    }

    @Test
    void emptyGrantDoesNotProvideCredentialsWhileOwnerCanManageThem() {
        assertRejected(MerchantErrorCodeEnum.FORBIDDEN,
                () -> new Member(1, 2, "开发者乙", false, Set.of()).require(CREDENTIAL));
        assertDoesNotThrow(() -> new Member(1, 2, "开发者乙", true, Set.of()).require(CREDENTIAL));
    }

    @Test
    void transferRequiresReviewAndAcceptanceByTheOriginalTarget() {
        var pending = new DeveloperMallTransferEntity(3, "mall1", "商城甲", TransferType.RECOVERY, TransferStatus.PENDING_REVIEW,
                1, 2, "已提供商城主体证明", null, DEADLINE);
        assertRejected(MerchantErrorCodeEnum.CONFLICT, () -> pending.accept(2, 1));
        var approved = pending.review(1, true, "已核验");
        assertEquals("已核验", approved.reviewNote());
        assertRejected(MerchantErrorCodeEnum.FORBIDDEN, () -> approved.accept(3, 1));
        assertRejected(MerchantErrorCodeEnum.CONFLICT, () -> approved.accept(2, 4));
        assertEquals(TransferStatus.ACCEPTED, approved.accept(2, 1).status());
        assertEquals(TransferStatus.AWAITING_ACCEPTANCE, approved.status());
    }

    private static void assertRejected(MerchantErrorCodeEnum code, org.junit.jupiter.api.function.Executable action) {
        assertEquals(code, assertThrows(MerchantException.class, action).getError());
    }
}
