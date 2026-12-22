package groupbuy.ops.cases.mall.operations;

import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsAuthorizationPort;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsAuthorizationPort.Decision;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession.Grant;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsTokenPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.adapter.port.ShopSsoMallPort;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MallOperationsSsoCaseServiceTest {
    private final MallOperationsAuthorizationPort authorization = mock(MallOperationsAuthorizationPort.class);
    private final ShopSsoMallPort malls = mock(ShopSsoMallPort.class);
    private final MallOperationsTokenPort tokens = mock(MallOperationsTokenPort.class);
    private final MallOperationsSsoCaseService service = new MallOperationsSsoCaseService(authorization, malls, tokens);
    private final Grant grant = new Grant("mall-a", "employee", "login-a", "version-1");

    @Test
    void publishesAndExchangesOnlyMallOperationsGrant() {
        when(authorization.verifyOperations("mall-a", "employee", "login-a")).thenReturn(new Decision("ALLOWED", "version-1"));
        when(tokens.issueOperationsLaunch(grant)).thenReturn("launch");
        when(tokens.findOperationsLaunch("launch")).thenReturn(Optional.of(grant));
        when(malls.findEnabledName("mall-a")).thenReturn(Optional.of("商城 A"));
        when(tokens.newWorkspaceToken()).thenReturn("session");

        assertThat(service.launch("mall-a", "employee", "login-a")).isEqualTo("launch");
        var result = service.exchange("launch");
        assertThat(result.workspaceToken()).isEqualTo("session");
        assertThat(result.session().mallId()).isEqualTo("mall-a");
        verify(tokens).exchangeOperations("launch", "session", new MallOperationsSession(grant, "商城 A"));
    }

    @Test
    void rejectsShopTokenBecauseItIsNotAMallOperationsSession() {
        assertCode(() -> service.authorize("shop-only-token"), "SHOP_SESSION_INVALID");
        verifyNoInteractions(authorization, malls);
    }

    @Test
    void revocationInvalidatesOnlyTheMallOperationsSession() {
        existingSession();
        when(authorization.verifyOperations("mall-a", "employee", "login-a")).thenReturn(new Decision("SHOP_ACCESS_DENIED", null));
        assertCode(() -> service.authorize("session"), "SHOP_ACCESS_DENIED");
        verify(tokens).revokeOperations("session");
        verify(tokens, never()).renewOperations("session");
    }

    @Test
    void changedAuthorizationVersionRequiresNewLaunch() {
        existingSession();
        when(authorization.verifyOperations("mall-a", "employee", "login-a")).thenReturn(new Decision("ALLOWED", "version-2"));
        assertCode(() -> service.authorize("session"), "SHOP_AUTHORIZATION_CHANGED");
        verify(tokens).revokeOperations("session");
    }

    @Test
    void verifierFailureDoesNotRevokeOrRenewAndSuccessfulRequestCanRenew() {
        existingSession();
        when(authorization.verifyOperations("mall-a", "employee", "login-a")).thenThrow(ShopSsoException.unavailable())
                .thenReturn(new Decision("ALLOWED", "version-1"));

        assertCode(() -> service.authorize("session"), "SHOP_AUTHORIZATION_UNAVAILABLE");
        verify(tokens, never()).revokeOperations("session");
        verify(tokens, never()).renewOperations("session");

        assertThat(service.authorize("session").mallName()).isEqualTo("商城 A");
        verify(tokens, never()).renewOperations("session");
        service.recordActivity("session");
        verify(tokens).renewOperations("session");
    }

    private void existingSession() {
        when(tokens.findOperationsSession("session")).thenReturn(Optional.of(new MallOperationsSession(grant, "商城 A")));
        when(malls.findEnabledName("mall-a")).thenReturn(Optional.of("商城 A"));
    }

    private void assertCode(Runnable attempt, String code) {
        assertThatThrownBy(attempt::run).isInstanceOfSatisfying(ShopSsoException.class,
                failure -> assertThat(failure.code()).isEqualTo(code));
    }
}
