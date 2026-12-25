package groupbuy.ops.cases.mall.developer;

import groupbuy.ops.cases.mall.developer.impl.OpsDeveloperMallRecoveryCaseService;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OpsDeveloperMallRecoveryCaseServiceTest {
    private static final String REVIEW = "onboarding:application:review";

    private final DeveloperMallService malls = mock(DeveloperMallService.class);
    private final SessionIdentityVO reviewer = mock(SessionIdentityVO.class);
    private final OpsDeveloperMallRecoveryCaseService service = new OpsDeveloperMallRecoveryCaseService(malls);

    @Test
    void deniedOperatorCannotReachRecoveryDomain() {
        doThrow(new OpsException(OpsErrorCodeEnum.FORBIDDEN)).when(reviewer).requirePermission(REVIEW);

        var failure = assertThrows(OpsException.class,
                () -> service.reviewRecovery(reviewer, 8L, true, "已核验"));

        assertEquals(OpsErrorCodeEnum.FORBIDDEN, failure.getError());
        verifyNoInteractions(malls);
    }

    @Test
    void translatesDomainConflictAtTheOperatorBoundary() {
        when(reviewer.id()).thenReturn(12L);
        doThrow(new MerchantException(MerchantErrorCodeEnum.CONFLICT, "商城负责人已变更"))
                .when(malls).reviewRecovery(12L, 8L, true, "已核验");

        var failure = assertThrows(OpsException.class,
                () -> service.reviewRecovery(reviewer, 8L, true, "已核验"));

        assertEquals(OpsErrorCodeEnum.CONFLICT, failure.getError());
        assertEquals("商城负责人已变更", failure.getMessage());
    }

    @Test
    void sendsOnlyTheVerifiedReviewerIdToTheDomain() {
        when(reviewer.id()).thenReturn(12L);

        service.reviewRecovery(reviewer, 8L, true, "已核验");

        verify(reviewer).requirePermission(REVIEW);
        verify(malls).reviewRecovery(12L, 8L, true, "已核验");
    }

    @Test
    void rejectsUnknownOperatorFilterBeforeQuerying() {
        var failure = assertThrows(OpsException.class,
                () -> service.recoveryRequests(reviewer, "UNKNOWN", 0, 10));

        assertEquals(OpsErrorCodeEnum.INVALID_PARAMETER, failure.getError());
        verifyNoInteractions(malls);
    }
}
