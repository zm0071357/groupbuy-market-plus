package groupbuy.ops.cases.shopsso;

import groupbuy.ops.domain.shopsso.ShopAssociationRepository;
import groupbuy.ops.domain.shopsso.ShopAuthorization;
import groupbuy.ops.domain.shopsso.ShopAuthorizationPort;
import groupbuy.ops.domain.shopsso.ShopSsoException;
import groupbuy.ops.domain.shopsso.ShopSsoGrant;
import groupbuy.ops.domain.shopsso.ShopSsoMallPort;
import groupbuy.ops.domain.shopsso.ShopSsoTokenPort;
import groupbuy.ops.domain.shopsso.ShopWorkspaceSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShopSsoCaseServiceTest {
    private final ShopAuthorizationPort mallAuthorization = mock(ShopAuthorizationPort.class);
    private final ShopSsoMallPort malls = mock(ShopSsoMallPort.class);
    private final ShopAssociationRepository shops = mock(ShopAssociationRepository.class);
    private final ShopSsoTokenPort tokens = mock(ShopSsoTokenPort.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final ShopSsoCaseService service = new ShopSsoCaseService(mallAuthorization, malls, shops, tokens, transactions);
    private final ShopAuthorization active = new ShopAuthorization("ALLOWED", "VIEW", "p1", "ACTIVE", "s1", "青禾");
    private final ShopSsoGrant grant = new ShopSsoGrant("mall-a", "employee", "login-a", "shop-a", active);

    @BeforeEach
    void setup() {
        when(malls.findEnabledName("mall-a")).thenReturn(Optional.of("商城 A"));
        when(mallAuthorization.verify("mall-a", "employee", "login-a", "shop-a")).thenReturn(active);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }

    @Test
    void issuingLaunchDoesNotYetRegisterAShop() {
        when(tokens.issueLaunch(grant)).thenReturn("launch");

        assertThat(service.launch("mall-a", "employee", "login-a", "shop-a")).isEqualTo("launch");
        verify(shops, never()).findOrCreate(any(), any());
    }

    @Test
    void firstViewerRegistersOnceWhenExchangingAndShopIdComesFromTheAssociation() {
        when(tokens.findLaunch("launch")).thenReturn(Optional.of(grant));
        when(shops.findOrCreate("mall-a", "shop-a")).thenReturn("m-shop");
        when(tokens.newWorkspaceToken()).thenReturn("session");

        var result = service.exchange("launch");

        assertThat(result.workspaceToken()).isEqualTo("session");
        assertThat(result.session().merchantId()).isEqualTo("m-shop");
        assertThat(result.session().permission()).isEqualTo("VIEW");
        assertThat(result.session().mallName()).isEqualTo("商城 A");
        verify(tokens).exchange(eq("launch"), eq("session"), any());
        verify(transactions).commit(any());
    }

    @Test
    void expiredOrUsedLaunchCannotBeExchanged() {
        when(tokens.findLaunch("launch")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.exchange("launch"))
                .isInstanceOfSatisfying(ShopSsoException.class, failure -> assertThat(failure.code()).isEqualTo("SHOP_LAUNCH_INVALID"));
        verify(shops, never()).findOrCreate(any(), any());
    }

    @Test
    void redisFailureRollsBackStoreAssociation() {
        when(tokens.findLaunch("launch")).thenReturn(Optional.of(grant));
        when(shops.findOrCreate("mall-a", "shop-a")).thenReturn("m-shop");
        when(tokens.newWorkspaceToken()).thenReturn("session");
        org.mockito.Mockito.doThrow(new IllegalStateException("transient")).when(tokens)
                .exchange(eq("launch"), eq("session"), any());

        assertThatThrownBy(() -> service.exchange("launch"))
                .isInstanceOfSatisfying(ShopSsoException.class, failure -> assertThat(failure.code()).isEqualTo("SHOP_WORKSPACE_UNAVAILABLE"));
        verify(transactions).rollback(any());
        verify(tokens).revoke("session");
    }

    @Test
    void suspendedShopCanOpenOnlyAnExistingAssociation() {
        when(mallAuthorization.verify("mall-a", "employee", "login-a", "shop-a")).thenReturn(
                new ShopAuthorization("ALLOWED", "MANAGE", "p1", "SUSPENDED", "s2", "青禾"));
        when(shops.findMerchantId("mall-a", "shop-a")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.launch("mall-a", "employee", "login-a", "shop-a"))
                .isInstanceOfSatisfying(ShopSsoException.class, failure -> assertThat(failure.code()).isEqualTo("SHOP_ONBOARDING_SUSPENDED"));
    }

    @Test
    void permissionVersionChangeRejectsAndRevokesOnlyThatWorkspace() {
        when(tokens.findSession("session")).thenReturn(Optional.of(new ShopWorkspaceSession(grant, "m-shop", "商城 A", "青禾")));
        when(mallAuthorization.verify("mall-a", "employee", "login-a", "shop-a"))
                .thenReturn(new ShopAuthorization("ALLOWED", "VIEW", "p3", "ACTIVE", "s1", "青禾"));

        assertThatThrownBy(() -> service.authorize("session", false))
                .isInstanceOfSatisfying(ShopSsoException.class, failure -> assertThat(failure.code()).isEqualTo("SHOP_AUTHORIZATION_CHANGED"));
        verify(tokens).revoke("session");
    }

    @Test
    void mallOutageRejectsQueryWithoutRevokingOrRenewingTheSession() {
        when(tokens.findSession("session")).thenReturn(Optional.of(new ShopWorkspaceSession(grant, "m-shop", "商城 A", "青禾")));
        when(mallAuthorization.verify("mall-a", "employee", "login-a", "shop-a")).thenThrow(ShopSsoException.unavailable());

        assertThatThrownBy(() -> service.authorize("session", true))
                .isInstanceOfSatisfying(ShopSsoException.class, failure -> assertThat(failure.code()).isEqualTo("SHOP_AUTHORIZATION_UNAVAILABLE"));
        verify(tokens, never()).renew("session");
        verify(tokens, never()).revoke("session");
    }
}
