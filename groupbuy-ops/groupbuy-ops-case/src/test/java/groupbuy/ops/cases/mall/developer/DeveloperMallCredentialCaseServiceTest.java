package groupbuy.ops.cases.mall.developer;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallCredentialIssuanceRepository;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Mall;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.function.Function;
import java.util.concurrent.atomic.AtomicBoolean;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CREDENTIAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DeveloperMallCredentialCaseServiceTest {

    private final DeveloperMallService malls = mock(DeveloperMallService.class);
    private final IDeveloperMallRepository mallRepository = mock(IDeveloperMallRepository.class);
    private final IDeveloperMallCredentialIssuanceRepository issuance =
            mock(IDeveloperMallCredentialIssuanceRepository.class);
    private final ICoreMallManagementPort core = mock(ICoreMallManagementPort.class);
    private final DeveloperMallCredentialCaseService service =
            new DeveloperMallCredentialCaseService(malls, mallRepository, issuance, core);
    private final AtomicBoolean holdingMallLock = new AtomicBoolean();

    @BeforeEach
    void invokeActionUnderMallLock() {
        when(mallRepository.withLockedMall(anyString(), any())).thenAnswer(call -> {
            holdingMallLock.set(true);
            try {
                return call.<Function<Mall, ?>>getArgument(1)
                        .apply(new Mall(call.getArgument(0), "测试商城", 12));
            } finally {
                holdingMallLock.set(false);
            }
        });
    }

    @Test
    void reservesAfterPermissionCheckAndIssuesOutsideMallTransaction() {
        CredentialVO credential = new CredentialVO("mall-a", "test-credential");
        when(issuance.finish(eq("mall-a"), anyString())).thenReturn(true);
        when(core.rotateMallCredential("mall-a")).thenAnswer(call -> {
            assertFalse(holdingMallLock.get());
            return credential;
        });

        assertEquals(credential, service.issue(12, "mall-a"));

        var verification = inOrder(mallRepository, malls, issuance, core);
        verification.verify(mallRepository).withLockedMall(eq("mall-a"), any());
        verification.verify(malls).requirePermission("mall-a", 12, CREDENTIAL);
        verification.verify(issuance).reserve(eq("mall-a"), anyString());
        verification.verify(core).rotateMallCredential("mall-a");
        verification.verify(issuance).finish(eq("mall-a"), anyString());
    }

    @Test
    void memberWithoutPermissionCannotChangeCredential() {
        doThrow(new MerchantException(MerchantErrorCodeEnum.FORBIDDEN))
                .when(malls).requirePermission("mall-b", 12, CREDENTIAL);

        assertThrows(MerchantException.class, () -> service.issue(12, "mall-b"));

        verifyNoInteractions(core, issuance);
    }

    @Test
    void uncertainRotationIsReportedWithoutRetryingTheWrite() {
        when(core.rotateMallCredential("mall-a"))
                .thenThrow(new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN));

        var failure = assertThrows(MerchantException.class, () -> service.issue(12, "mall-a"));

        assertEquals(MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN, failure.getError());
        verify(core).rotateMallCredential("mall-a");
        verify(issuance, never()).finish(anyString(), anyString());
    }

    @Test
    void expiredAttemptDoesNotReturnCredential() {
        when(core.rotateMallCredential("mall-a")).thenReturn(new CredentialVO("mall-a", "test-credential"));
        when(issuance.finish(eq("mall-a"), anyString())).thenReturn(false);

        var failure = assertThrows(MerchantException.class, () -> service.issue(12, "mall-a"));

        assertEquals(MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN, failure.getError());
        verify(core).rotateMallCredential("mall-a");
    }

    @Test
    void knownCoreRejectionReleasesReservation() {
        when(core.rotateMallCredential("mall-a"))
                .thenThrow(new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE));

        var failure = assertThrows(MerchantException.class, () -> service.issue(12, "mall-a"));

        assertEquals(MerchantErrorCodeEnum.OPS_UNAVAILABLE, failure.getError());
        verify(issuance).finish(eq("mall-a"), anyString());
    }
}
