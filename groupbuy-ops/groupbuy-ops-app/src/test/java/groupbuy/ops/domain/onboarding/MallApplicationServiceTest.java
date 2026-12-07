package groupbuy.ops.domain.onboarding;

import groupbuy.ops.domain.configuration.CoreConfigurationPort;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Credential;
import groupbuy.ops.domain.onboarding.MallApplication.Status;
import groupbuy.ops.domain.onboarding.MallApplicationService.Details;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.PermissionKind;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MallApplicationServiceTest {
    private static final String CALLBACK = "https://mall.example.com/group-buy";
    private static final Details DETAILS = new Details("mall-a", "测试商城", CALLBACK, "张三", "test@example.com");
    private final MallApplicationRepository repository = mock(MallApplicationRepository.class);
    private final CoreConfigurationPort core = mock(CoreConfigurationPort.class);
    private final SystemRepository system = mock(SystemRepository.class);
    private final MallApplicationService service = new MallApplicationService(repository, core, system);

    @BeforeEach
    void transaction() {
        when(system.writeInTransaction(any())).thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
        when(system.permissions(1L)).thenReturn(List.of(
                grant(MallApplicationService.LIST), grant(MallApplicationService.REVIEW),
                grant(MallApplicationService.COMMISSION), grant("config:mall:register")));
    }

    @Test
    void repeatSubmissionReturnsOriginalApplicationAndOtherApplicantCannotReadIt() {
        MallApplication original = application(Status.PENDING_REVIEW, false);
        when(repository.find("mall-a", "applicant")).thenReturn(Optional.of(original));
        when(repository.find(4L, false)).thenReturn(Optional.of(original));

        assertEquals(4L, service.submit("applicant", DETAILS).id());
        assertEquals(OpsError.NOT_FOUND, assertThrows(OpsException.class,
                () -> service.applicantDetail("another", 4L)).getError());
        verify(repository, never()).insert(any());
    }

    @Test
    void rejectedApplicationCanBeResubmittedByOwner() {
        MallApplication rejected = application(Status.REJECTED, false);
        when(repository.find(4L, true)).thenReturn(Optional.of(rejected));
        when(repository.update(any(MallApplication.class), eq(Status.REJECTED))).thenReturn(true);

        MallApplication submitted = service.resubmit("applicant", 4L, DETAILS);

        assertEquals(Status.PENDING_REVIEW, submitted.status());
        assertNull(submitted.rejectionReason());
        assertEquals(4L, submitted.id());
    }

    @Test
    void reviewCannotOverwriteAConcurrentStateChange() {
        when(repository.find(4L, true)).thenReturn(Optional.of(application(Status.PENDING_REVIEW, false)));
        assertEquals(OpsError.CONFLICT, assertThrows(OpsException.class, () -> service.approve(1L, 4L)).getError());
    }

    @Test
    void cannotOpenBeforeCommissionPasses() {
        when(repository.find(4L, true)).thenReturn(Optional.of(application(Status.PENDING_OPEN, false)));
        assertEquals(OpsError.CONFLICT, assertThrows(OpsException.class, () -> service.open(1L, 4L)).getError());
        verifyNoInteractions(core);
    }

    @Test
    void lostCredentialResponseCanRecoverWithoutIssuingAgain() {
        MallApplication ready = application(Status.PENDING_OPEN, true);
        when(repository.find(4L, true)).thenReturn(Optional.of(ready));
        when(repository.update(any(MallApplication.class), eq(Status.PENDING_OPEN))).thenReturn(true);
        when(core.registerMallApplication(ready.registrationId(), "mall-a", "测试商城", CALLBACK))
                .thenThrow(new OpsException(OpsError.CORE_WRITE_UNCERTAIN))
                .thenReturn(new Credential("mall-a", null));

        assertEquals(OpsError.CORE_WRITE_UNCERTAIN, assertThrows(OpsException.class, () -> service.open(1L, 4L)).getError());
        assertNull(service.open(1L, 4L).token());
        verify(repository).update(argThat(application -> application.status() == Status.OPENED), eq(Status.PENDING_OPEN));
    }

    @Test
    void occupiedMallIdentifierReturnsTheApplicationToTheApplicant() {
        MallApplication ready = application(Status.PENDING_OPEN, true);
        when(repository.find(4L, true)).thenReturn(Optional.of(ready));
        when(repository.update(any(MallApplication.class), eq(Status.PENDING_OPEN))).thenReturn(true);
        when(core.registerMallApplication(ready.registrationId(), "mall-a", "测试商城", CALLBACK))
                .thenThrow(new OpsException(OpsError.MALL_IDENTIFIER_TAKEN));

        assertEquals(OpsError.MALL_IDENTIFIER_TAKEN,
                assertThrows(OpsException.class, () -> service.open(1L, 4L)).getError());
        verify(repository).update(argThat(application -> application.status() == Status.REJECTED
                && application.rejectionReason().contains("已被占用")), eq(Status.PENDING_OPEN));
    }

    @Test
    void openedApplicationDoesNotExposePreviousCredential() {
        when(repository.find(4L, true)).thenReturn(Optional.of(application(Status.OPENED, true)));
        assertNull(service.open(1L, 4L).token());
        verifyNoInteractions(core);
    }

    private static MallApplication application(Status status, boolean commissionPassed) {
        return new MallApplication(4, "d1ce5d52-8225-4030-b2fd-a8201bc365a5", "applicant", "mall-a", "测试商城",
                CALLBACK, "张三", "test@example.com", status, "缺少联调资料", commissionPassed, null,
                Instant.EPOCH, Instant.EPOCH);
    }

    private static PermissionGrant grant(String code) {
        return new PermissionGrant(code, null, code, PermissionKind.ACTION, 0);
    }
}
