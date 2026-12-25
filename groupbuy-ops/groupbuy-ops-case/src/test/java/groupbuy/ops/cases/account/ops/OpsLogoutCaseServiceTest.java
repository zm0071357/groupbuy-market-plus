package groupbuy.ops.cases.account.ops;

import groupbuy.ops.cases.account.ops.impl.OpsLogoutCaseService;
import groupbuy.ops.domain.account.ops.service.IOpsLogoutService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpsLogoutCaseServiceTest {

    private static final String TASK_ID = "logout-test-task";
    private static final String TOKEN = "logout-test-session";
    private static final long ACTOR_ID = 17L;

    private final IOpsLogoutService service = mock(IOpsLogoutService.class);
    private final OpsLogoutCaseService useCase = new OpsLogoutCaseService();

    @BeforeEach
    void injectDependencies() {
        ReflectionTestUtils.setField(useCase, "service", service);
    }

    @Test
    void persistenceFailureLeavesSessionAvailable() {
        var failure = new IllegalStateException("database unavailable");
        when(service.requestLogout(ACTOR_ID, TOKEN)).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> useCase.logout(TOKEN, ACTOR_ID)));

        verify(service, never()).revokePending(any());
    }

    @Test
    void revocationFailureIsRetriedBeforeRecordingSuccess() {
        var failure = new IllegalStateException("session store unavailable");
        when(service.requestLogout(ACTOR_ID, TOKEN)).thenReturn(TASK_ID);
        when(service.revokePending(TASK_ID)).thenThrow(failure).thenReturn(Optional.of(ACTOR_ID));
        when(service.findDueTaskIds(any(Instant.class), anyInt())).thenReturn(List.of(TASK_ID));

        assertSame(failure, assertThrows(IllegalStateException.class, () -> useCase.logout(TOKEN, ACTOR_ID)));
        useCase.retryDue();

        var order = inOrder(service);
        order.verify(service).requestLogout(ACTOR_ID, TOKEN);
        order.verify(service).revokePending(TASK_ID);
        order.verify(service).postpone(eq(TASK_ID), any(Instant.class));
        order.verify(service).revokePending(TASK_ID);
        order.verify(service).recordCompletion(TASK_ID);
    }

    @Test
    void revokedSessionReturnsSuccessEvenIfAuditMustBeRetried() {
        when(service.requestLogout(ACTOR_ID, TOKEN)).thenReturn(TASK_ID);
        when(service.revokePending(TASK_ID)).thenReturn(Optional.of(ACTOR_ID));
        doThrow(new IllegalStateException("audit unavailable")).doNothing().when(service).recordCompletion(TASK_ID);
        when(service.findDueTaskIds(any(Instant.class), anyInt())).thenReturn(List.of(TASK_ID));

        assertDoesNotThrow(() -> useCase.logout(TOKEN, ACTOR_ID));
        useCase.retryDue();

        var order = inOrder(service);
        order.verify(service).revokePending(TASK_ID);
        order.verify(service).recordCompletion(TASK_ID);
        order.verify(service).postpone(eq(TASK_ID), any(Instant.class));
        order.verify(service).revokePending(TASK_ID);
        order.verify(service).recordCompletion(TASK_ID);
    }
}
