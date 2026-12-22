package groupbuy.ops.cases.mall.management;

import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MallGameplayCaseServiceTest {
    private final ICoreMallManagementPort core = mock(ICoreMallManagementPort.class);
    private final MallGameplayRepository repository = mock(MallGameplayRepository.class);
    private final MallGameplayCaseService service = new MallGameplayCaseService(core, repository);
    private final SessionIdentityVO operator = actor(RoleCodeEnum.OPERATOR);

    @Test
    void platformOperatorSeesAllPlayTypesForAnExistingUnconfiguredMall() {
        existingMall();
        when(repository.view("mall-a")).thenReturn(new MallGameplayRepository.View(MallGameplay.ALL, null));

        assertEquals(List.of("ORDINARY", "LADDER", "OLD_BRINGS_NEW", "SKIP_GROUP"),
                service.read(operator, "mall-a").gameplay().playTypes());
    }

    @Test
    void emptySelectionExplicitlyClosesAllPlayTypes() {
        existingMall();

        var emptyPolicy = MallGameplay.parse(List.of());
        when(repository.change("mall-a", emptyPolicy, operator.id()))
                .thenReturn(new MallGameplayRepository.View(emptyPolicy, null));

        assertEquals(List.of(), service.update(operator, "mall-a", List.of()).gameplay().playTypes());

        verify(repository).change("mall-a", emptyPolicy, operator.id());
    }

    @Test
    void repositoryIsUntouchedForUnknownMallOrNonOperator() {
        when(core.exists("mall-a")).thenReturn(false);
        assertEquals(OpsErrorCodeEnum.NOT_FOUND,
                assertThrows(OpsException.class, () -> service.read(operator, "mall-a")).getError());
        assertEquals(OpsErrorCodeEnum.FORBIDDEN,
                assertThrows(OpsException.class, () -> service.update(actor(RoleCodeEnum.DEVELOPER), "mall-a",
                        List.of("ORDINARY"))).getError());
        verifyNoInteractions(repository);
    }

    @Test
    void unknownAndDuplicateTypesAreRejected() {
        existingMall();
        assertEquals(OpsErrorCodeEnum.INVALID_PARAMETER, assertThrows(OpsException.class,
                () -> service.update(operator, "mall-a", List.of("ORDINARY", "ORDINARY"))).getError());
        assertEquals(OpsErrorCodeEnum.INVALID_PARAMETER, assertThrows(OpsException.class,
                () -> service.update(operator, "mall-a", List.of("UNKNOWN"))).getError());
        verifyNoInteractions(repository);
    }

    private void existingMall() {
        when(core.exists("mall-a")).thenReturn(true);
    }

    private static SessionIdentityVO actor(RoleCodeEnum role) {
        return new SessionIdentityVO(7, "operator", "运营", 0, Set.of(role), List.of(
                new PermissionGrantVO("config:mall:gameplay", "config:mall", "玩法授权", PermissionKindEnum.ACTION, 66)));
    }
}
