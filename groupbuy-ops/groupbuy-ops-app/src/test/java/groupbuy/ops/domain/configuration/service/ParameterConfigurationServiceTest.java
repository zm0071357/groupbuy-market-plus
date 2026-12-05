package groupbuy.ops.domain.configuration.service;

import groupbuy.ops.domain.configuration.CoreConfigurationPort;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Credential;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.PermissionKind;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ParameterConfigurationServiceTest {

    private static final long ACTOR = 23L;
    private final CoreConfigurationPort core = mock(CoreConfigurationPort.class);
    private final SystemRepository system = mock(SystemRepository.class);
    private final ParameterConfigurationService service = new ParameterConfigurationService(core, system);

    @Test
    void profilePermissionCannotSetMallStatusOrGlobalParameters() {
        grant(ParameterConfigurationService.MALL_UPDATE);

        assertEquals(OpsError.FORBIDDEN, assertThrows(OpsException.class,
                () -> service.setMallEnabled(ACTOR, "mall-1", false)).getError());
        assertEquals(OpsError.FORBIDDEN, assertThrows(OpsException.class,
                () -> service.updateParameter(ACTOR, "cutRange", "30")).getError());
        verifyNoInteractions(core);
    }

    @Test
    void auditCredentialRotationWithMallIdAndOutcomeOnly() {
        grant(ParameterConfigurationService.MALL_ROTATE_CREDENTIAL);
        Credential issued = new Credential("mall-1", "example-token");
        when(core.rotateMallCredential("mall-1")).thenReturn(issued);

        assertSame(issued, service.rotateMallCredential(ACTOR, "mall-1"));
        assertFalse(issued.toString().contains("example-token"));

        InOrder order = inOrder(core, system);
        order.verify(system).appendAudit(ACTOR, "ROTATE_MALL_CREDENTIAL", "mall-1", "STARTED");
        order.verify(core).rotateMallCredential("mall-1");
        order.verify(system).appendAudit(ACTOR, "ROTATE_MALL_CREDENTIAL", "mall-1", "SUCCESS");
    }

    @Test
    void recordAnUnconfirmedWriteAsUnknownRatherThanFailed() {
        grant(ParameterConfigurationService.DCC_UPDATE);
        OpsException uncertainty = new OpsException(OpsError.CORE_WRITE_UNCERTAIN);
        when(core.updateParameter("scBlack", "")).thenThrow(uncertainty);

        assertSame(uncertainty, assertThrows(OpsException.class, () -> service.updateParameter(ACTOR, "scBlack", "")));

        InOrder order = inOrder(core, system);
        order.verify(system).appendAudit(ACTOR, "UPDATE_DCC_PARAMETER", "scBlack", "STARTED");
        order.verify(core).updateParameter("scBlack", "");
        order.verify(system).appendAudit(ACTOR, "UPDATE_DCC_PARAMETER", "scBlack", "UNKNOWN");
    }

    @Test
    void rejectInvalidPageAndUnlistedParameterBeforeCallingCore() {
        grant(ParameterConfigurationService.DCC_UPDATE, ParameterConfigurationService.MALL_LIST);

        assertEquals(OpsError.INVALID_PARAMETER, assertThrows(OpsException.class,
                () -> service.listMalls(ACTOR, "", 101)).getError());
        assertEquals(OpsError.INVALID_PARAMETER, assertThrows(OpsException.class,
                () -> service.updateParameter(ACTOR, "../cutRange", "30")).getError());
        verifyNoInteractions(core);
    }

    private void grant(String... codes) {
        when(system.permissions(ACTOR)).thenReturn(List.of(codes).stream()
                .map(code -> new PermissionGrant(code, null, code, PermissionKind.ACTION, 0))
                .toList());
    }
}
