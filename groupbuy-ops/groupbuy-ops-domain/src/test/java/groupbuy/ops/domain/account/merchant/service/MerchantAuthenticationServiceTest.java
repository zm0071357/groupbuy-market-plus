package groupbuy.ops.domain.account.merchant.service;

import groupbuy.ops.domain.account.merchant.adapter.port.IMerchantPasswordPort;
import groupbuy.ops.domain.account.merchant.adapter.repository.IMerchantAccountRepository;
import groupbuy.ops.domain.account.merchant.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.account.merchant.service.impl.MerchantAuthenticationService;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MerchantAuthenticationServiceTest {

    private static final long ACCOUNT_ID = 87L;
    private static final String EMAIL = "developer@example.test";
    private static final String USERNAME = "00000087";
    private static final String PASSWORD = "merchant-test-password";
    private static final String HASH = "test-hash";

    private final IMerchantAccountRepository accounts = mock(IMerchantAccountRepository.class);
    private final IMerchantPasswordPort passwords = mock(IMerchantPasswordPort.class);
    private final MerchantAuthenticationService authentication = new MerchantAuthenticationService();

    @BeforeEach
    void injectPorts() {
        ReflectionTestUtils.setField(authentication, "accounts", accounts);
        ReflectionTestUtils.setField(authentication, "passwords", passwords);
    }

    @Test
    void unknownEmailStillChecksPasswordWithoutAnAccountHash() {
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.empty());

        var failure = assertThrows(MerchantException.class,
                () -> authentication.authenticateByEmail(" Developer@example.test ", PASSWORD));

        assertThat(failure.getError()).isEqualTo(MerchantErrorCodeEnum.INVALID_CREDENTIALS);
        verify(passwords).matches(PASSWORD, null);
    }

    @Test
    void disabledMerchantReturnsTheErrorForTheAuthenticationScenario() {
        when(accounts.findById(ACCOUNT_ID))
                .thenReturn(Optional.of(account(false, AccountRoleEnum.MALL_DEVELOPER, USERNAME)));
        when(passwords.matches(PASSWORD, HASH)).thenReturn(true);

        assertThat(assertThrows(MerchantException.class,
                () -> authentication.authenticateByAccountId(ACCOUNT_ID, PASSWORD)).getError())
                .isEqualTo(MerchantErrorCodeEnum.INVALID_CREDENTIALS);
        assertThat(assertThrows(MerchantException.class,
                () -> authentication.authenticateVerifiedEmail(ACCOUNT_ID)).getError())
                .isEqualTo(MerchantErrorCodeEnum.INVALID_CREDENTIALS);
        assertThat(assertThrows(MerchantException.class,
                () -> authentication.requireActiveSessionAccount(ACCOUNT_ID)).getError())
                .isEqualTo(MerchantErrorCodeEnum.UNAUTHENTICATED);
    }

    @Test
    void resendRequiresAnAssignedUsernameAndTheVerifiedEmailOwner() {
        var legacy = account(true, AccountRoleEnum.MALL_DEVELOPER, null);
        var registered = account(true, AccountRoleEnum.MALL_DEVELOPER, USERNAME);
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(legacy), Optional.of(registered));
        when(passwords.matches(PASSWORD, HASH)).thenReturn(true);
        when(accounts.isVerifiedEmailOwner(ACCOUNT_ID, EMAIL)).thenReturn(false, true);

        assertThat(assertThrows(MerchantException.class,
                () -> authentication.requireRegistrationNoticeRecipient(EMAIL, PASSWORD)).getError())
                .isEqualTo(MerchantErrorCodeEnum.FORBIDDEN);
        assertThat(assertThrows(MerchantException.class,
                () -> authentication.requireRegistrationNoticeRecipient(EMAIL, PASSWORD)).getError())
                .isEqualTo(MerchantErrorCodeEnum.FORBIDDEN);
        assertThat(authentication.requireRegistrationNoticeRecipient(EMAIL, PASSWORD)).isEqualTo(registered.identity());
    }

    @Test
    void onlyAMallDeveloperCanActAsAMallApplicant() {
        var developer = new MerchantIdentityVO(ACCOUNT_ID, EMAIL, AccountRoleEnum.MALL_DEVELOPER);
        var merchant = new MerchantIdentityVO(ACCOUNT_ID, EMAIL, AccountRoleEnum.MERCHANT);

        assertThat(developer.requireMallApplicantId()).isEqualTo(ACCOUNT_ID);
        assertThat(assertThrows(MerchantException.class, merchant::requireMallApplicantId).getError())
                .isEqualTo(MerchantErrorCodeEnum.FORBIDDEN);
        verifyNoInteractions(accounts, passwords);
    }

    private static MerchantAccountEntity account(boolean enabled, AccountRoleEnum role, String username) {
        return MerchantAccountEntity.builder()
                .id(ACCOUNT_ID)
                .email(EMAIL)
                .passwordHash(HASH)
                .role(role)
                .enabled(enabled)
                .username(username)
                .build();
    }
}
